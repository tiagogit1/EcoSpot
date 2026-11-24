package pt.ubi.ecoponto.data.model;

/** Uma linha da classificação: posição, nome, nível e pontos no período escolhido. */
public class Classificado {
    /** Id da conta (o id do documento em /ranking). */
    public final String uid;
    public final String nome;
    /** Nome do nível, calculado com os pontos de sempre. */
    public final String nivel;
    /** Pontos no período (semana, mês ou desde sempre). */
    public final long pontos;
    /** Posição (empates partilham a mesma posição: 1, 2, 2, 4…). */
    public final int posicao;
    /** true = é o próprio utilizador. */
    public final boolean eu;

    public Classificado(String uid, String nome, String nivel, long pontos, int posicao, boolean eu) {
        this.uid = uid;
        this.nome = nome;
        this.nivel = nivel;
        this.pontos = pontos;
        this.posicao = posicao;
        this.eu = eu;
    }
}
