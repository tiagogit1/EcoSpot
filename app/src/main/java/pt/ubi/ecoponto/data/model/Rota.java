package pt.ubi.ecoponto.data.model;

import java.util.List;

/** Percurso devolvido pelo serviço de rotas. Cada ponto é {latitude, longitude}. */
public class Rota {
    public final List<double[]> pontos;
    public final double distanciaMetros;
    public final double duracaoSegundos;

    public Rota(List<double[]> pontos, double distanciaMetros, double duracaoSegundos) {
        this.pontos = pontos;
        this.distanciaMetros = distanciaMetros;
        this.duracaoSegundos = duracaoSegundos;
    }
}
