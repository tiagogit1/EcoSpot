package pt.ubi.ecoponto.util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import pt.ubi.ecoponto.R;

/**
 * Decide o contentor certo a partir da embalagem descrita no Open Food Facts.
 *
 * Usa três fontes, da mais fiável para a menos fiável:
 * <ol>
 *   <li>as partes da embalagem ("packagings": material, forma e destino);</li>
 *   <li>os materiais ("packaging_materials_tags");</li>
 *   <li>o texto livre ("packaging", "packaging_text", "packaging_tags").</li>
 * </ol>
 * As regras seguem a separação portuguesa: pacotes de bebida e cartões compostos
 * (Tetra Pak, tubos de batatas, C/PAP 80–84) vão para o AMARELO, não para o azul.
 *
 * Lógica pura (sem Android), coberta por testes unitários.
 */
public final class Triagem {

    public enum Contentor {
        AMARELO(R.string.contentor_amarelo, R.string.contentor_amarelo_info, R.color.ecoponto_amarelo),
        AZUL(R.string.contentor_azul, R.string.contentor_azul_info, R.color.ecoponto_azul),
        VERDE(R.string.contentor_verde, R.string.contentor_verde_info, R.color.ecoponto_verde),
        DESCONHECIDO(R.string.contentor_desconhecido, R.string.contentor_desconhecido_info, R.color.ecoponto_cinza);

        /** Recursos de texto (traduzidos conforme a língua do telemóvel). */
        public final int nome;
        public final int descricao;
        public final int cor;

        Contentor(int nome, int descricao, int cor) {
            this.nome = nome;
            this.descricao = descricao;
            this.cor = cor;
        }
    }

    /** Uma parte da embalagem (ex.: frasco de vidro + tampa de metal). */
    public static final class Parte {
        public final String material;
        public final String forma;
        public final String reciclagem;

        public Parte(String material, String forma, String reciclagem) {
            this.material = material;
            this.forma = forma;
            this.reciclagem = reciclagem;
        }
    }

    // Nota: Pattern.UNICODE_CHARACTER_CLASS não é suportado no Android (lança exceção).
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    // Pacotes de bebida e cartões compostos (ECAL): parecem cartão mas vão para o AMARELO.
    // Inclui os códigos de reciclagem C/PAP 80–84 ("84-c-pap" no Open Food Facts).
    private static final Pattern ECAL = Pattern.compile(
            "\\b(tetra\\w*|bri[ck]k?|brique|beverage|comp[oó]sit\\w*|multilayer\\w*|multicouche\\w*"
                    + "|8[0-4]\\s*c\\s*pap|c\\s*/\\s*pap)\\b", FLAGS);
    // Plástico (incluindo os polímeros pelo nome), metal, películas e tubos/bisnagas.
    private static final Pattern AMARELO = Pattern.compile(
            "\\b(pl[aá]st\\w*|kunststoff\\w*|metal\\w*|m[eé]tal\\w*|alum[ií]n\\w*|steel|a[cç]o|latas?|cans?|tin"
                    + "|drink\\s*can|pet|r\\s*pet|hdpe|ldpe|pebd|pead|pp|ps|pvc|eps|esferovite"
                    + "|pol[iy]\\s*(?:et|eth|prop|est|sty)\\w*|pel[ií]cula|filme?|foil|blister"
                    + "|saquetas?|sacos? de pl[aá]stico|tub[eo]s?|bisnagas?)\\b", FLAGS);
    private static final Pattern AZUL = Pattern.compile(
            "\\b(pap\\w*|cart\\w*|card\\w*|karton\\w*|corrugated)\\b", FLAGS);
    private static final Pattern VERDE = Pattern.compile("\\b(glass|glas|vidr\\w*|verre)\\b", FLAGS);
    // Alfabeto cirílico (produtos importados): \\b não funciona com estas letras no Android.
    private static final Pattern AMARELO_CIRILICO = Pattern.compile("(пласт|метал|алумин|фолио)", FLAGS);
    private static final Pattern AZUL_CIRILICO = Pattern.compile("(картон|хартия|бумаг)", FLAGS);
    private static final Pattern VERDE_CIRILICO = Pattern.compile("(стъкл|стекл)", FLAGS);

    private Triagem() {
    }

    // ------------------------------------------------------------ códigos de barras

    /** Tira espaços e hífenes que as pessoas escrevem ao copiar o código ("560 1234…"). */
    public static String limparCodigo(String codigo) {
        return codigo == null ? "" : codigo.replaceAll("[\\s-]", "");
    }

    /**
     * Código de produto válido: 8, 12, 13 ou 14 algarismos com o algarismo de controlo
     * certo (EAN-8, UPC-A, EAN-13, GTIN-14) ou um UPC-E (8 algarismos). Apanha os enganos
     * ao escrever o código à mão antes de ir à internet.
     */
    public static boolean codigoValido(String codigo) {
        if (codigo == null || !codigo.matches("\\d{8}|\\d{12,14}")) return false;
        if (controloCerto(codigo)) return true;
        String upcA = upcEparaUpcA(codigo);
        return upcA != null && controloCerto(upcA);
    }

    /** Algarismo de controlo GS1 (o último): pesos 3 e 1 alternados a partir da direita. */
    public static boolean controloCerto(String codigo) {
        int soma = 0;
        for (int i = codigo.length() - 2, peso = 3; i >= 0; i--, peso = 4 - peso) {
            soma += (codigo.charAt(i) - '0') * peso;
        }
        return (10 - soma % 10) % 10 == codigo.charAt(codigo.length() - 1) - '0';
    }

    /**
     * Expande um UPC-E (8 algarismos, começa por 0 ou 1) para UPC-A (12). O Open Food
     * Facts guarda alguns produtos só com o código longo.
     *
     * @return o UPC-A, ou null se não for um UPC-E
     */
    public static String upcEparaUpcA(String c) {
        if (c == null || !c.matches("[01]\\d{7}")) return null;
        String m = c.substring(1, 7);
        char s = c.charAt(0), controlo = c.charAt(7), ultimo = m.charAt(5);
        String meio;
        if (ultimo <= '2') {
            meio = m.substring(0, 2) + ultimo + "0000" + m.substring(2, 5);
        } else if (ultimo == '3') {
            meio = m.substring(0, 3) + "00000" + m.substring(3, 5);
        } else if (ultimo == '4') {
            meio = m.substring(0, 4) + "00000" + m.charAt(4);
        } else {
            meio = m.substring(0, 5) + "0000" + ultimo;
        }
        return s + meio + controlo;
    }

    // ------------------------------------------------------------------- decisão

    /** Só com texto livre (mantido para compatibilidade e testes). */
    public static Set<Contentor> decidir(String embalagem) {
        return decidir(embalagem, null, null);
    }

    /**
     * Decide os contentores juntando as três fontes do Open Food Facts.
     *
     * @return os contentores (ordem: amarelo, azul, verde); vazio se não houver informação
     */
    public static Set<Contentor> decidir(String texto, List<String> materiais, List<Parte> partes) {
        Set<Contentor> r = EnumSet.noneOf(Contentor.class);
        if (partes != null) {
            for (Parte p : partes) {
                if (p != null) r.addAll(daParte(p.material, p.forma, p.reciclagem));
            }
        }
        if (materiais != null) {
            for (String m : materiais) r.addAll(daParte(m, null, null));
        }
        r.addAll(doTexto(texto));
        return new LinkedHashSet<>(r);
    }

    /**
     * Uma parte da embalagem: o material decide; só se não houver material se usa o
     * destino indicado. O destino vem muitas vezes das regras de outro país (ex.: na
     * Alemanha os pacotes de leite vão para o "paper bin"), por isso fica em último.
     */
    static Set<Contentor> daParte(String material, String forma, String reciclagem) {
        String txt = normalizar(nn(material) + " " + nn(forma));
        Set<Contentor> r = EnumSet.noneOf(Contentor.class);
        if (ECAL.matcher(txt).find()) {
            r.add(Contentor.AMARELO);
            return r;
        }
        boolean plastico = AMARELO.matcher(txt).find();
        boolean papel = AZUL.matcher(txt).find();
        if (plastico && papel) {
            r.add(Contentor.AMARELO); // papel plastificado/laminado: tratado como composto
            return r;
        }
        if (plastico) r.add(Contentor.AMARELO);
        if (papel) r.add(Contentor.AZUL);
        if (VERDE.matcher(txt).find()) r.add(Contentor.VERDE);
        if (!r.isEmpty() || reciclagem == null) return r;

        String dest = normalizar(reciclagem).toLowerCase(java.util.Locale.ROOT);
        if (dest.contains("glass")) r.add(Contentor.VERDE);
        else if (dest.contains("plastic") || dest.contains("metal") || dest.contains("brick")) r.add(Contentor.AMARELO);
        else if (dest.contains("paper") || dest.contains("cardboard")) r.add(Contentor.AZUL);
        return r;
    }

    /** Texto livre: as mesmas regras, com os compostos a anular o "azul". */
    static Set<Contentor> doTexto(String embalagem) {
        Set<Contentor> r = EnumSet.noneOf(Contentor.class);
        if (embalagem == null || embalagem.trim().isEmpty()) return r;
        String t = normalizar(embalagem);
        boolean ecal = ECAL.matcher(t).find();
        if (ecal || AMARELO.matcher(t).find() || AMARELO_CIRILICO.matcher(t).find()) {
            r.add(Contentor.AMARELO);
        }
        if (!ecal && (AZUL.matcher(t).find() || AZUL_CIRILICO.matcher(t).find())) {
            r.add(Contentor.AZUL);
        }
        if (VERDE.matcher(t).find() || VERDE_CIRILICO.matcher(t).find()) {
            r.add(Contentor.VERDE);
        }
        return r;
    }

    /** Prepara o texto: corrige os acentos estragados e separa as etiquetas ("en:pp-5"). */
    static String normalizar(String s) {
        return reparar(s).replace('-', ' ').replace('_', ' ');
    }

    /**
     * Muitos produtos do Open Food Facts têm acentos estragados por dupla codificação
     * ("PlÃ¡stico" em vez de "Plástico"). Volta a ler esses bytes como UTF-8.
     */
    static String reparar(String s) {
        if (s == null) return "";
        String r = s;
        for (int i = 0; i < 3 && r.indexOf('Ã') >= 0; i++) {
            for (int k = 0; k < r.length(); k++) {
                if (r.charAt(k) > 0xFF) return r; // tem outros alfabetos: não é este problema
            }
            String t = new String(r.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
            if (t.indexOf('�') >= 0) return r;
            r = t;
        }
        return r;
    }

    private static String nn(String s) {
        return s == null ? "" : s;
    }

    // -------------------------------------------------------------------- cache

    /** Converte para texto guardável na cache (ex.: "AMARELO,VERDE"). */
    public static String paraTexto(Set<Contentor> contentores) {
        List<String> nomes = new ArrayList<>();
        for (Contentor c : contentores) nomes.add(c.name());
        return String.join(",", nomes);
    }

    public static List<Contentor> deTexto(String texto) {
        List<Contentor> r = new ArrayList<>();
        if (texto != null) {
            // A cache guarda "versão:contentores" (ex.: "2:AMARELO,VERDE").
            int dois = texto.indexOf(':');
            if (dois >= 0) texto = texto.substring(dois + 1);
            for (String s : texto.split(",")) {
                try {
                    r.add(Contentor.valueOf(s.trim()));
                } catch (IllegalArgumentException ignored) {
                    // valor desconhecido na cache: ignora
                }
            }
        }
        if (r.isEmpty()) r.add(Contentor.DESCONHECIDO);
        return r;
    }
}
