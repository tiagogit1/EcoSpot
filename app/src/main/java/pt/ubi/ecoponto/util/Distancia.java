package pt.ubi.ecoponto.util;

/**
 * Distância entre dois pontos GPS (fórmula de Haversine). Não depende do Android,
 * ao contrário de Location.distanceBetween, por isso pode ser usada em testes unitários.
 */
public final class Distancia {

    private static final double RAIO_TERRA_METROS = 6_371_000;

    private Distancia() {
    }

    public static double metros(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * RAIO_TERRA_METROS * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
