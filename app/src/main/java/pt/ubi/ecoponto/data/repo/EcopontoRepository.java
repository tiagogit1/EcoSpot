package pt.ubi.ecoponto.data.repo;

import android.content.Context;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import pt.ubi.ecoponto.data.local.AppDatabase;
import pt.ubi.ecoponto.data.local.Concelho;
import pt.ubi.ecoponto.data.local.EcopontoDao;
import pt.ubi.ecoponto.data.model.Ecoponto;
import pt.ubi.ecoponto.data.model.Rota;
import pt.ubi.ecoponto.data.remote.ApiClient;
import pt.ubi.ecoponto.data.remote.ClienteOverpass;
import pt.ubi.ecoponto.data.remote.EgfResponse;
import pt.ubi.ecoponto.data.remote.OsrmResponse;
import pt.ubi.ecoponto.data.remote.OverpassResponse;
import pt.ubi.ecoponto.util.AreaGeografica;
import retrofit2.Response;

/**
 * Ecopontos e rotas. Os métodos são síncronos e fazem rede/disco: têm de ser
 * chamados fora da thread principal (ver MapViewModel, que usa ExecutorService).
 */
public class EcopontoRepository {

    private static final int SEGUNDOS_POR_SERVIDOR = 12;
    private static final String[] SERVIDORES = {
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://overpass-api.de/api/interpreter",
            "https://overpass.private.coffee/api/interpreter",
    };

    /** Nome do material "resíduos indiferenciados" (contentor verde-escuro). */
    public static final String LIXO_COMUM = "Lixo comum";
    public static final String ELETRICOS = "Equipamentos elétricos";

    /**
     * Pontos de entrega em lojas. Pelo Regulamento (UE) 2023/1542 (art. 62.º),
     * quem vende pilhas tem de receber as usadas sem obrigar a comprar nada; as
     * lojas de eletrónica e bricolage recebem também pequenos equipamentos
     * elétricos. Só se usam cadeias conhecidas, que vendem pilhas com certeza.
     */
    static final String LOJAS_SHOP = "^(supermarket|electronics|doityourself|hardware|department_store)$";
    static final String LOJAS_NOMES = "Continente|Pingo Doce|Lidl|Aldi|Mercadona|Intermarch|Minipre"
            + "|Meu Super|Worten|Radio Popular|Leroy Merlin|Bricomarch|AKI|Fnac|Staples";
    private static final java.util.regex.Pattern NOMES_LOJAS =
            java.util.regex.Pattern.compile(LOJAS_NOMES, java.util.regex.Pattern.CASE_INSENSITIVE);

    private final EcopontoDao dao;

    private final AreaGeografica concelho;

    public EcopontoRepository(Context ctx) {
        dao = AppDatabase.get(ctx).ecopontos();
        concelho = Concelho.area(ctx);
    }

    /** Ecopontos guardados dentro de um retângulo (zona visível do mapa). */
    public List<Ecoponto> naArea(double minLat, double maxLat, double minLon, double maxLon) {
        return dao.naArea(minLat, maxLat, minLon, maxLon, 1500);
    }

    public boolean temDadosEgf() {
        return dao.contarDesde(Ecoponto.BASE_ID_EGF_LIXO) > 0;
    }

    /**
     * Descarrega os ecopontos oficiais da Linha da Reciclagem (Grupo EGF, que
     * inclui a Resiestrela, responsável pela Covilhã) e guarda no Room os que
     * ficam dentro do concelho da Covilhã (cerca de 400). O serviço devolve o
     * país inteiro (≈ 0,9 MB comprimidos), por isso faz-se uma vez por semana.
     *
     * @return número de ecopontos guardados
     */
    public int atualizarEgf() throws IOException {
        Response<EgfResponse> r = ApiClient.linhaDaReciclagem().ecopontos().execute();
        EgfResponse corpo = r.body();
        if (!r.isSuccessful() || corpo == null || !corpo.success || corpo.locations == null) {
            throw new IOException("Linha da Reciclagem indisponível (HTTP " + r.code() + ")");
        }
        List<Ecoponto> lista = new ArrayList<>(corpo.locations.size());
        for (EgfResponse.Local l : corpo.locations) {
            Ecoponto e = deEgf(l);
            // Só se guardam os ecopontos do concelho da Covilhã.
            if (e != null && concelho.contem(e.lat, e.lon)) lista.add(e);
        }
        if (lista.isEmpty()) throw new IOException("Resposta sem ecopontos");
        dao.substituirEgf(lista);
        return lista.size();
    }

    /** Converte um registo da EGF; devolve null se não for um local de reciclagem válido. */
    static Ecoponto deEgf(EgfResponse.Local l) {
        if (l == null || l.type == null) return null;
        double lat, lon;
        try {
            lat = Double.parseDouble(l.latitude);
            lon = Double.parseDouble(l.longitude);
        } catch (NumberFormatException | NullPointerException ex) {
            return null;
        }
        if (lat == 0 || lon == 0) return null;

        String t = l.type;
        Ecoponto e = new Ecoponto();
        e.id = Ecoponto.BASE_ID_EGF + l.id;
        e.lat = lat;
        e.lon = lon;
        if (t.contains("Ecocentro")) {
            e.nome = "Ecocentro";
            e.tipos = "Embalagens, Papel e cartão, Vidro, Pilhas, Óleos, Equipamentos elétricos, Monos";
        } else if (t.contains("Vidrão")) {
            e.nome = "Vidrão";
            e.tipos = "Vidro";
        } else if (t.contains("Ecoponto") || t.contains("Ilha") || t.contains("Ecolugar")) {
            e.nome = t.contains("RSU") ? "Ecoponto (com contentor de lixo comum)" : "Ecoponto";
            // "RSU" = resíduos urbanos indiferenciados: o contentor verde-escuro ao lado.
            e.tipos = t.contains("RSU")
                    ? "Embalagens, Papel e cartão, Vidro, " + LIXO_COMUM
                    : "Embalagens, Papel e cartão, Vidro";
        } else if (t.equals("RSU")) {
            e.id = Ecoponto.BASE_ID_EGF_LIXO + l.id; // intervalo sem pontos
            e.nome = "Contentor do lixo comum";
            e.tipos = LIXO_COMUM;
        } else {
            return null; // "Particulares e Provisórios" e outros que não são para o público
        }
        return e;
    }

    /**
     * Vai buscar ao OpenStreetMap todos os locais de reciclagem do concelho da
     * Covilhã (uma só pesquisa pela área do concelho) e substitui os guardados.
     * Pede nós, vias e relações (nwr): muitos ecopontos e ecocentros estão
     * desenhados como áreas e não como pontos.
     *
     * @return número de ecopontos guardados
     */
    public int atualizarOsm() throws IOException {
        String query = String.format(Locale.ROOT,
                "[out:json][timeout:25];area(%d)->.c;(nwr[\"amenity\"=\"recycling\"](area.c);"
                        // Contentores do lixo comum (verde-escuros) sem ecoponto ao lado.
                        + "nwr[\"amenity\"=\"waste_disposal\"][\"waste\"!~\"organic|biowaste|food\"](area.c););"
                        + "out center 3000;",
                Concelho.AREA_OVERPASS);

        ClienteOverpass cliente = new ClienteOverpass(Arrays.asList(SERVIDORES), ApiClient.overpass(),
                SEGUNDOS_POR_SERVIDOR);
        OverpassResponse corpo = cliente.pedir(query);
        List<Ecoponto> lista = converter(corpo);

        // Lojas num pedido à parte: se falhar, os ecopontos atualizam na mesma e
        // mantêm-se as lojas que já estavam guardadas.
        List<Ecoponto> lojas;
        try {
            lojas = converter(cliente.pedir(String.format(Locale.ROOT,
                    "[out:json][timeout:25];area(%d)->.c;nwr[\"shop\"~\"" + LOJAS_SHOP
                            + "\"](area.c);out center tags 500;", Concelho.AREA_OVERPASS)));
        } catch (IOException e) {
            lojas = dao.entre(Ecoponto.BASE_ID_OSM_LOJA, Ecoponto.FIM_ID_OSM_LOJA);
        }
        lista.addAll(lojas);
        dao.substituirOsm(lista);
        return lista.size();
    }

    /**
     * Converte a resposta do Overpass. As lojas só entram se forem das cadeias
     * conhecidas: o filtro pelo nome é feito aqui e não no servidor, porque uma
     * expressão regular sem distinção de maiúsculas fazia o pedido exceder o tempo.
     */
    private List<Ecoponto> converter(OverpassResponse corpo) {
        List<Ecoponto> lista = new ArrayList<>();
        if (corpo.elements != null) {
            for (OverpassResponse.Elemento el : corpo.elements) {
                if (el.tags != null && el.tags.get("shop") != null && !lojaConhecida(el.tags)) continue;
                Ecoponto e = new Ecoponto();
                // Os IDs de nós, vias e relações podem coincidir: separa-os por tipo.
                e.id = "way".equals(el.type) ? el.id + 4_000_000_000_000L
                        : "relation".equals(el.type) ? el.id + 8_000_000_000_000L : el.id;
                // Contentores do lixo comum: intervalo de ids reservado (sem pontos).
                if (el.tags != null && "waste_disposal".equals(el.tags.get("amenity"))) {
                    e.id += Ecoponto.BASE_ID_OSM_LIXO;
                } else if (el.tags != null && el.tags.get("shop") != null) {
                    e.id += Ecoponto.BASE_ID_OSM_LOJA;
                }
                boolean temCentro = el.center != null;
                e.lat = temCentro ? el.center.lat : el.lat;
                e.lon = temCentro ? el.center.lon : el.lon;
                if (!concelho.contem(e.lat, e.lon)) continue;
                e.nome = nome(el.tags);
                e.tipos = tipos(el.tags);
                lista.add(e);
            }
        }
        return lista;
    }

    /** Loja de uma cadeia que vende pilhas com certeza (nome ou marca). */
    static boolean lojaConhecida(Map<String, String> tags) {
        String nome = (tags.get("name") == null ? "" : tags.get("name")) + " "
                + (tags.get("brand") == null ? "" : tags.get("brand"));
        return NOMES_LOJAS.matcher(nome).find();
    }

    /** Percurso a pé mais rápido entre dois pontos. */
    public Rota rota(double latDe, double lonDe, double latPara, double lonPara) throws IOException {
        String coords = String.format(Locale.ROOT, "%f,%f;%f,%f", lonDe, latDe, lonPara, latPara);
        Response<OsrmResponse> r;
        try {
            r = ApiClient.osrm().rota(coords).execute();
        } catch (RuntimeException e) {
            throw new IOException("Resposta inválida do serviço de rotas", e); // JSON inválido
        }
        return deOsrm(r.isSuccessful() ? r.body() : null, r.code());
    }

    /** Converte a resposta do OSRM ([lon, lat]) numa Rota ({lat, lon}). Testada à parte. */
    public static Rota deOsrm(OsrmResponse corpo, int codigoHttp) throws IOException {
        if (corpo == null || corpo.routes == null || corpo.routes.isEmpty()) {
            throw new IOException("Não foi possível calcular a rota (HTTP " + codigoHttp + ")");
        }
        OsrmResponse.Percurso p = corpo.routes.get(0);
        List<double[]> pontos = new ArrayList<>();
        if (p.geometry != null && p.geometry.coordinates != null) {
            for (List<Double> c : p.geometry.coordinates) {
                if (c.size() >= 2) pontos.add(new double[]{c.get(1), c.get(0)});
            }
        }
        return new Rota(pontos, p.distance, p.duration);
    }

    private static String nome(Map<String, String> tags) {
        if (tags != null) {
            if ("waste_disposal".equals(tags.get("amenity"))) return "Contentor do lixo comum";
            if (tags.get("shop") != null) {
                String loja = tags.get("name") != null ? tags.get("name") : tags.get("brand");
                return loja != null ? loja : "Loja";
            }
            String tipo = tags.get("recycling_type");
            if ("centre".equals(tipo)) {
                return tags.get("name") != null ? tags.get("name") : "Ecocentro";
            }
            if ("reverse_vending_machine".equals(tipo)) return "Máquina de depósito de embalagens";
            if (tags.get("name") != null) return tags.get("name");
            if (tags.get("operator") != null) return "Ecoponto " + tags.get("operator");
        }
        return "Ecoponto";
    }

    /** Traduz as etiquetas "recycling:xxx=yes" do OSM para materiais legíveis. */
    /** Etiquetas do OpenStreetMap -> materiais legíveis (package-private para testes). */
    static String tipos(Map<String, String> tags) {
        Set<String> r = new LinkedHashSet<>();
        if (tags != null && "waste_disposal".equals(tags.get("amenity"))) return LIXO_COMUM;
        if (tags != null && tags.get("shop") != null) {
            String s = tags.get("shop");
            boolean eletricos = s.equals("electronics") || s.equals("doityourself") || s.equals("hardware");
            return eletricos ? "Pilhas, " + ELETRICOS : "Pilhas";
        }
        if (tags != null && "reverse_vending_machine".equals(tags.get("recycling_type"))) {
            // Máquinas de depósito: garrafas de plástico e latas (embalagens).
            r.add("Embalagens");
        }
        if (tags != null) {
            for (Map.Entry<String, String> t : tags.entrySet()) {
                if (!t.getKey().startsWith("recycling:") || !"yes".equals(t.getValue())) continue;
                String k = t.getKey().substring("recycling:".length());
                if (k.contains("glass")) r.add("Vidro");
                else if (k.contains("paper") || k.contains("cardboard") || k.equals("cartons")
                        || k.contains("newspaper") || k.contains("magazines")) r.add("Papel e cartão");
                else if (k.contains("plastic") || k.contains("cans") || k.contains("metal")
                        || k.contains("beverage_cartons")) r.add("Embalagens");
                else if (k.contains("batter")) r.add("Pilhas");
                else if (k.contains("clothes") || k.contains("shoes")) r.add("Roupa");
                else if (k.contains("oil")) r.add("Óleos");
                else if (k.contains("electr")) r.add("Equipamentos elétricos");
            }
        }
        return r.isEmpty() ? "Materiais não especificados" : String.join(", ", r);
    }
}
