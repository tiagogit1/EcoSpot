package pt.ubi.ecoponto.data.model;

/** Linha genérica para as listas (ranking, histórico, pedidos). */
public class Linha {
    public final String titulo;
    public final String subtitulo;
    public final String extra;

    public Linha(String titulo, String subtitulo, String extra) {
        this.titulo = titulo;
        this.subtitulo = subtitulo;
        this.extra = extra;
    }
}
