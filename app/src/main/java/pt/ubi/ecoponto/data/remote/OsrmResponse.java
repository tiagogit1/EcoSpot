package pt.ubi.ecoponto.data.remote;

import java.util.List;

public class OsrmResponse {
    public String code;
    public List<Percurso> routes;

    public static class Percurso {
        public double distance;
        public double duration;
        public Geometria geometry;
    }

    public static class Geometria {
        /** Lista de pares [longitude, latitude]. */
        public List<List<Double>> coordinates;
    }
}
