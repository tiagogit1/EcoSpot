package pt.ubi.ecoponto.util;

/**
 * Contas da classificação, em lógica pura (testável sem Android): posições com
 * empates e quantos pontos faltam para subir.
 */
public final class Classificacao {

    /** Quantas pessoas a lista mostra (a posição de quem fica de fora é contada à parte). */
    public static final int TOP = 50;

    private Classificacao() {
    }

    /**
     * Posições de uma lista ordenada por pontos (do maior para o menor). Quem tem os
     * mesmos pontos fica na mesma posição e a seguinte salta: 1, 2, 2, 4.
     */
    public static int[] posicoes(long[] pontos) {
        int[] p = new int[pontos.length];
        for (int i = 0; i < pontos.length; i++) {
            p[i] = i > 0 && pontos[i] == pontos[i - 1] ? p[i - 1] : i + 1;
        }
        return p;
    }

    /** O que falta para subir: pontos em falta e a posição que se alcança. */
    public static final class Objetivo {
        public final long pontos;
        /** Posição que se alcança ao juntar esses pontos. */
        public final int posicao;

        Objetivo(long pontos, int posicao) {
            this.pontos = pontos;
            this.posicao = posicao;
        }
    }

    /**
     * @param pontos pontos do top, ordenados do maior para o menor
     * @param meus   os pontos do utilizador no mesmo período
     * @return o objetivo seguinte, ou null se já está em 1.º lugar (ou não há dados)
     */
    public static Objetivo objetivo(long[] pontos, long meus) {
        int[] pos = posicoes(pontos);
        // O mais fraco de quem está à frente: igualá-lo dá a posição dele. Quem está
        // fora do top tem toda a lista à frente, por isso o objetivo é o último dela.
        for (int i = pontos.length - 1; i >= 0; i--) {
            if (pontos[i] > meus) return new Objetivo(pontos[i] - meus, pos[i]);
        }
        return null;
    }
}
