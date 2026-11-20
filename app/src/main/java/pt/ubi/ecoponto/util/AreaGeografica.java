package pt.ubi.ecoponto.util;

import java.util.List;

/**
 * Polígono de uma área geográfica (ex.: o limite do concelho da Covilhã), com
 * teste "ponto dentro do polígono" pelo método do raio (ray casting).
 * Lógica pura, sem Android, coberta por testes unitários.
 */
public final class AreaGeografica {

    /** Anéis exteriores; cada ponto é {latitude, longitude}. */
    private final List<double[][]> aneis;
    public final double minLat, maxLat, minLon, maxLon;

    public AreaGeografica(List<double[][]> aneis) {
        this.aneis = aneis;
        double a = 90, b = -90, c = 180, d = -180;
        for (double[][] anel : aneis) {
            for (double[] p : anel) {
                a = Math.min(a, p[0]);
                b = Math.max(b, p[0]);
                c = Math.min(c, p[1]);
                d = Math.max(d, p[1]);
            }
        }
        minLat = a;
        maxLat = b;
        minLon = c;
        maxLon = d;
    }

    public boolean contem(double lat, double lon) {
        // Teste rápido pelo retângulo envolvente antes do polígono.
        if (lat < minLat || lat > maxLat || lon < minLon || lon > maxLon) return false;
        for (double[][] anel : aneis) {
            if (dentroDoAnel(lat, lon, anel)) return true;
        }
        return false;
    }

    private static boolean dentroDoAnel(double lat, double lon, double[][] anel) {
        boolean dentro = false;
        for (int i = 0, j = anel.length - 1; i < anel.length; j = i++) {
            double yi = anel[i][0], xi = anel[i][1];
            double yj = anel[j][0], xj = anel[j][1];
            if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) {
                dentro = !dentro;
            }
        }
        return dentro;
    }

    /** Anéis do polígono (para desenhar o limite no mapa). */
    public List<double[][]> aneis() {
        return aneis;
    }

    public double centroLat() {
        return (minLat + maxLat) / 2;
    }

    public double centroLon() {
        return (minLon + maxLon) / 2;
    }
}
