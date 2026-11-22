package pt.ubi.ecoponto.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import pt.ubi.ecoponto.R;

/** Decide o contentor certo a partir da descrição da embalagem (Open Food Facts). */
public final class Triagem {

    public enum Contentor {
        AMARELO("Ecoponto amarelo", "Plástico, metal e pacotes de bebida", R.color.ecoponto_amarelo),
        AZUL("Ecoponto azul", "Papel e cartão", R.color.ecoponto_azul),
        VERDE("Ecoponto verde", "Vidro", R.color.ecoponto_verde),
        DESCONHECIDO("Sem informação", "Vê o símbolo na embalagem; na dúvida, lixo indiferenciado", R.color.ecoponto_cinza);

        public final String nome;
        public final String descricao;
        public final int cor;

        Contentor(String nome, String descricao, int cor) {
            this.nome = nome;
            this.descricao = descricao;
            this.cor = cor;
        }
    }

    // Nota: Pattern.UNICODE_CHARACTER_CLASS não é suportado no Android (lança exceção).
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    // Pacotes de bebida e embalagens de cartão compósito (ECAL: Tetra Pak, "composite
    // carton", "brique"...) parecem cartão mas em Portugal vão para o AMARELO.
    private static final Pattern ECAL = Pattern.compile(
            "\\b(tetra\\w*|bri[ck]k?|brique|beverage|comp[oó]sit\\w*|multilayer\\w*|multicouche\\w*)\\b",
            FLAGS);
    // Plástico, metal e outras embalagens (inclui alemão "Kunststoff" e tubos/bisnagas).
    private static final Pattern AMARELO = Pattern.compile(
            "\\b(pl[aá]st\\w*|kunststoff\\w*|metal\\w*|alum[ií]n\\w*|steel|a[cç]o|latas?|cans?|tin"
                    + "|pet|r-pet|hdpe|ldpe|pp|tub[eo]s?|bisnagas?)\\b", FLAGS);
    private static final Pattern AZUL = Pattern.compile("\\b(pap\\w*|cart\\w*|card\\w*|karton\\w*)\\b", FLAGS);
    private static final Pattern VERDE = Pattern.compile("\\b(glass|glas|vidr\\w*|verre)\\b", FLAGS);
    // Alfabeto cirílico (produtos importados): \\b não funciona com estas letras no Android.
    private static final Pattern AMARELO_CIRILICO = Pattern.compile("(пласт|метал|алумин)", FLAGS);
    private static final Pattern AZUL_CIRILICO = Pattern.compile("(картон|хартия|бумаг)", FLAGS);
    private static final Pattern VERDE_CIRILICO = Pattern.compile("(стъкл|стекл)", FLAGS);

    private Triagem() {
    }

    /** Códigos de produto: 8 a 14 algarismos (EAN-8, UPC-A/E, EAN-13, GTIN-14). */
    public static boolean codigoValido(String codigo) {
        return codigo != null && codigo.matches("\\d{8,14}");
    }

    /** Devolve os contentores adequados; conjunto vazio se não houver informação suficiente. */
    public static Set<Contentor> decidir(String embalagem) {
        Set<Contentor> r = new LinkedHashSet<>();
        if (embalagem == null || embalagem.trim().isEmpty()) return r;
        boolean ecal = ECAL.matcher(embalagem).find();
        if (ecal || AMARELO.matcher(embalagem).find() || AMARELO_CIRILICO.matcher(embalagem).find()) {
            r.add(Contentor.AMARELO);
        }
        if (!ecal && (AZUL.matcher(embalagem).find() || AZUL_CIRILICO.matcher(embalagem).find())) {
            r.add(Contentor.AZUL);
        }
        if (VERDE.matcher(embalagem).find() || VERDE_CIRILICO.matcher(embalagem).find()) {
            r.add(Contentor.VERDE);
        }
        return r;
    }

    /** Converte para texto guardável na cache (ex.: "AMARELO,VERDE"). */
    public static String paraTexto(Set<Contentor> contentores) {
        List<String> nomes = new ArrayList<>();
        for (Contentor c : contentores) nomes.add(c.name());
        return String.join(",", nomes);
    }

    public static List<Contentor> deTexto(String texto) {
        List<Contentor> r = new ArrayList<>();
        if (texto != null) {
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
