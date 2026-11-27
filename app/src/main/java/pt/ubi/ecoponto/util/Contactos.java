package pt.ubi.ecoponto.util;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import pt.ubi.ecoponto.data.model.Contacto;

/**
 * Lista de contactos úteis, em lógica pura (testável sem Android): ler o JSON que
 * vem com a app, aplicar as correções da Câmara (Firestore) e escolher os de um tema.
 */
public final class Contactos {

    public static final String TEMA_VOLUMOSOS = "volumosos";

    private Contactos() {
    }

    /** Tema dos contactos de um tipo de reporte (ex.: "report:Caixote cheio"). */
    public static String temaReporte(String tipo) {
        return "report:" + tipo;
    }

    /** Lê o JSON que vem com a app (res/raw/contactos.json). */
    public static List<Contacto> deJson(String json) {
        List<Contacto> l = new Gson().fromJson(json, new TypeToken<List<Contacto>>() { }.getType());
        return l == null ? new ArrayList<>() : l;
    }

    /**
     * Junta os contactos da app com os da Câmara: o mesmo id substitui os campos que
     * vierem preenchidos; um id novo acrescenta um contacto (precisa de nome e temas).
     *
     * @param correcoes id do documento → campos (como vêm do Firestore)
     */
    public static List<Contacto> juntar(List<Contacto> base, Map<String, Map<String, Object>> correcoes) {
        Map<String, Contacto> porId = new LinkedHashMap<>();
        for (Contacto c : base) porId.put(c.id, c);
        for (Map.Entry<String, Map<String, Object>> e : correcoes.entrySet()) {
            Contacto c = porId.get(e.getKey());
            if (c == null) {
                c = new Contacto();
                c.id = e.getKey();
            }
            aplicar(c, e.getValue());
            if (c.nome != null && c.temas != null) porId.put(c.id, c);
        }
        return new ArrayList<>(porId.values());
    }

    @SuppressWarnings("unchecked")
    static void aplicar(Contacto c, Map<String, Object> m) {
        if (m == null) return;
        if (m.get("nome") instanceof String) c.nome = (String) m.get("nome");
        if (m.get("descricao") instanceof String) c.descricao = (String) m.get("descricao");
        if (m.get("horario") instanceof String) c.horario = (String) m.get("horario");
        if (m.get("telefone") instanceof String) c.telefone = soAlgarismos((String) m.get("telefone"));
        if (m.get("email") instanceof String) c.email = (String) m.get("email");
        if (m.get("site") instanceof String && ((String) m.get("site")).startsWith("https://")) {
            c.site = (String) m.get("site");
        }
        if (m.get("gratuito") instanceof Boolean) c.gratuito = (Boolean) m.get("gratuito");
        if (m.get("ativo") instanceof Boolean) c.ativo = (Boolean) m.get("ativo");
        if (m.get("ordem") instanceof Number) c.ordem = ((Number) m.get("ordem")).intValue();
        if (m.get("lat") instanceof Number) c.lat = ((Number) m.get("lat")).doubleValue();
        if (m.get("lng") instanceof Number) c.lng = ((Number) m.get("lng")).doubleValue();
        if (m.get("temas") instanceof List) {
            List<String> t = new ArrayList<>();
            for (Object o : (List<Object>) m.get("temas")) if (o instanceof String) t.add((String) o);
            c.temas = t;
        }
    }

    /** Os contactos ativos de um ou mais temas, sem repetidos, pela ordem definida. */
    public static List<Contacto> doTema(List<Contacto> todos, String... temas) {
        List<Contacto> r = new ArrayList<>();
        List<String> pedidos = Arrays.asList(temas);
        for (Contacto c : todos) {
            if (Boolean.FALSE.equals(c.ativo) || c.temas == null) continue;
            for (String t : c.temas) {
                if (pedidos.contains(t)) {
                    r.add(c);
                    break;
                }
            }
        }
        r.sort((a, b) -> Integer.compare(a.ordem, b.ordem));
        return r;
    }

    /** "275 330 600" → "275330600" (o marcador do telefone aceita os dois). */
    static String soAlgarismos(String s) {
        return s.replaceAll("[^0-9+]", "");
    }
}
