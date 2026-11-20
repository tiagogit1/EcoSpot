package pt.ubi.ecoponto.data.remote;

import java.util.List;
import java.util.Map;

/** Resposta JSON do Overpass, desserializada pelo Gson. */
public class OverpassResponse {
    public List<Elemento> elements;

    public static class Elemento {
        /** "node", "way" ou "relation". */
        public String type;
        public long id;
        public double lat;
        public double lon;
        public Map<String, String> tags;
        /** Só para vias/áreas (pedido com "out center"): ponto central. */
        public Centro center;
    }

    public static class Centro {
        public double lat;
        public double lon;
    }
}
