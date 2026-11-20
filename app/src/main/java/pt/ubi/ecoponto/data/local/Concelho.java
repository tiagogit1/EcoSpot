package pt.ubi.ecoponto.data.local;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import pt.ubi.ecoponto.util.AreaGeografica;

/**
 * Limite do concelho da Covilhã, lido de assets/concelho_covilha.json.
 * Origem: OpenStreetMap, relação 5384331 (simplificada a ~30 m), licença ODbL.
 * A app só guarda e mostra ecopontos dentro deste limite.
 */
public final class Concelho {

    /** Id da área do concelho no Overpass (3 600 000 000 + id da relação OSM). */
    public static final long AREA_OVERPASS = 3_600_000_000L + 5_384_331L;
    public static final String NOME = "Covilhã";

    private static volatile AreaGeografica area;

    private Concelho() {
    }

    public static AreaGeografica area(Context ctx) {
        if (area == null) {
            synchronized (Concelho.class) {
                if (area == null) area = ler(ctx.getApplicationContext());
            }
        }
        return area;
    }

    private static AreaGeografica ler(Context ctx) {
        try (InputStream in = ctx.getAssets().open("concelho_covilha.json")) {
            byte[] bytes = new byte[in.available()];
            int lidos = 0;
            while (lidos < bytes.length) {
                int n = in.read(bytes, lidos, bytes.length - lidos);
                if (n < 0) break;
                lidos += n;
            }
            JSONArray aneis = new JSONObject(new String(bytes, 0, lidos, StandardCharsets.UTF_8))
                    .getJSONArray("aneis");
            List<double[][]> r = new ArrayList<>();
            for (int i = 0; i < aneis.length(); i++) {
                JSONArray anel = aneis.getJSONArray(i);
                double[][] pontos = new double[anel.length()][];
                for (int j = 0; j < anel.length(); j++) {
                    JSONArray p = anel.getJSONArray(j);
                    pontos[j] = new double[]{p.getDouble(0), p.getDouble(1)};
                }
                r.add(pontos);
            }
            return new AreaGeografica(r);
        } catch (IOException | org.json.JSONException e) {
            throw new IllegalStateException("Limite do concelho em falta nos assets", e);
        }
    }
}
