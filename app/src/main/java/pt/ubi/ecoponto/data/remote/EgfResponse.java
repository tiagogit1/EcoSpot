package pt.ubi.ecoponto.data.remote;

import java.util.List;

/** Resposta da Linha da Reciclagem. As coordenadas vêm como texto. */
public class EgfResponse {
    public boolean success;
    public List<Local> locations;

    public static class Local {
        public long id;
        /** Ex.: "Ecoponto", "RSU e Ecoponto", "Vidrão", "Ecocentro". */
        public String type;
        public String latitude;
        public String longitude;
    }
}
