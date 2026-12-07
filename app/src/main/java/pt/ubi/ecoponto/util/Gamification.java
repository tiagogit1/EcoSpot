package pt.ubi.ecoponto.util;

import java.time.LocalDate;

import pt.ubi.ecoponto.R;

/** Regras de gamificação: pontos, níveis e streak. Lógica pura, testável sem Android. */
public final class Gamification {

    // Os valores e limites têm de coincidir com o firestore.rules (é o servidor que decide).
    public static final int PONTOS_CHECKIN = 20;
    public static final int PONTOS_REPORT = 10;
    public static final int MAX_VISITAS_DIA = 5;
    public static final int MAX_REPORTES_PONTOS_DIA = 3;

    private static final long DIA_MS = 86_400_000L;
    private static final long SEMANA_MS = 7 * DIA_MS;
    /** Raio máximo (metros) para validar a presença junto do ecoponto. */
    public static final float RAIO_METROS = 15f;

    public enum Nivel {
        SEMENTE("Semente", R.string.nivel_semente, 0),
        REBENTO("Rebento", R.string.nivel_rebento, 50),
        ARVORE("Árvore", R.string.nivel_arvore, 200),
        GUARDIAO("Guardião", R.string.nivel_guardiao, 500),
        HEROI("Herói", R.string.nivel_heroi, 1000);

        /** Nome em português, guardado no ranking. */
        public final String nome;
        /** Nome a mostrar, na língua do telemóvel. */
        public final int texto;
        public final int minimo;

        Nivel(String nome, int texto, int minimo) {
            this.nome = nome;
            this.texto = texto;
            this.minimo = minimo;
        }

        /** Nível com este nome em português, ou null se não existir. */
        public static Nivel porNome(String nome) {
            for (Nivel n : values()) if (n.nome.equals(nome)) return n;
            return null;
        }
    }

    private Gamification() {
    }

    public static Nivel nivel(long pontos) {
        Nivel atual = Nivel.SEMENTE;
        for (Nivel n : Nivel.values()) {
            if (pontos >= n.minimo) atual = n;
        }
        return atual;
    }

    /** Nível seguinte, ou null se já está no nível máximo. */
    public static Nivel proximo(Nivel n) {
        int i = n.ordinal() + 1;
        return i < Nivel.values().length ? Nivel.values()[i] : null;
    }

    /** Percentagem (0-100) do caminho entre o nível atual e o seguinte. */
    public static int progresso(long pontos) {
        Nivel atual = nivel(pontos);
        Nivel seguinte = proximo(atual);
        if (seguinte == null) return 100;
        return (int) (100 * (pontos - atual.minimo) / (seguinte.minimo - atual.minimo));
    }

    /** Número do dia (UTC) desde 1970. Igual ao "hoje()" das regras do Firestore. */
    public static long dia(long epochMs) {
        return Math.floorDiv(epochMs, DIA_MS);
    }

    /** Número da semana (segunda a domingo, UTC). Igual ao "semana()" das regras. */
    public static long semana(long epochMs) {
        // 1/1/1970 foi uma quinta-feira: +3 dias faz as semanas começarem à segunda.
        return Math.floorDiv(epochMs + 3 * DIA_MS, SEMANA_MS);
    }

    /** Mês como ano*100 + mês (ex.: 202611), em UTC. Igual ao "mes()" das regras. */
    public static long mes(long epochMs) {
        LocalDate d = LocalDate.ofEpochDay(dia(epochMs));
        return d.getYear() * 100L + d.getMonthValue();
    }

    /**
     * Novo streak ao abrir a app: mantém-se se já abriu hoje, aumenta se o último
     * uso foi ontem e recomeça em 1 em qualquer outro caso.
     */
    public static long novoStreak(Long ultimoDia, long hoje, long streakAtual) {
        if (ultimoDia == null) return 1;
        if (ultimoDia == hoje) return Math.max(streakAtual, 1);
        if (ultimoDia == hoje - 1) return streakAtual + 1;
        return 1;
    }
}
