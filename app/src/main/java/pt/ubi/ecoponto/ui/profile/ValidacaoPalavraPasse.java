package pt.ubi.ecoponto.ui.profile;

/**
 * Regras da nova palavra-passe, verificadas antes de ir ao servidor.
 * Lógica pura (sem Android), coberta por testes unitários.
 */
public final class ValidacaoPalavraPasse {

    public static final String FALTA_ATUAL = "falta_atual";
    public static final String CURTA = "curta";
    public static final String FRACA = "fraca";
    public static final String IGUAL = "igual";
    public static final String DIFERENTES = "diferentes";

    private ValidacaoPalavraPasse() {
    }

    /** @return null se estiver tudo bem, ou o código do primeiro problema. */
    public static String problema(String atual, String nova, String repetir, int minimo) {
        if (atual == null || atual.isEmpty()) return FALTA_ATUAL;
        if (nova == null || nova.length() < minimo) return CURTA;
        boolean letra = false, numero = false;
        for (char c : nova.toCharArray()) {
            if (Character.isLetter(c)) letra = true;
            if (Character.isDigit(c)) numero = true;
        }
        if (!letra || !numero) return FRACA;
        if (nova.equals(atual)) return IGUAL;
        if (!nova.equals(repetir)) return DIFERENTES;
        return null;
    }
}
