package pt.ubi.ecoponto.data.model;

/** Linha genérica para as listas (ranking, histórico, pedidos). */
public class Linha {
    public final String titulo;
    public final String subtitulo;
    public final String extra;
    /** Id do documento de origem (ex.: uid no ranking), ou null. */
    public final String id;

    public Linha(String titulo, String subtitulo, String extra) {
        this(titulo, subtitulo, extra, null);
    }

    public Linha(String titulo, String subtitulo, String extra, String id) {
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        this.extra = extra;
        this.id = id;
    }
}
