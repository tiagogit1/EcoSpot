package pt.ubi.ecoponto.data.remote;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Ponto único de criação dos clientes Retrofit (um OkHttpClient partilhado). */
public final class ApiClient {

    private static final String USER_AGENT = "EcoPontoApp/1.0 (trabalho academico PDM)";

    private static OkHttpClient http;
    private static OverpassApi overpass;
    private static OsrmApi osrm;
    private static OpenFoodFactsApi off;
    private static LinhaDaReciclagemApi egf;

    private ApiClient() {
    }

    private static synchronized OkHttpClient http() {
        if (http == null) {
            http = new OkHttpClient.Builder()
                    // Tempos de espera explícitos: a app nunca fica pendurada à espera da rede.
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    // As APIs públicas usadas exigem um User-Agent identificável.
                    .addInterceptor(chain -> {
                        Request pedido = chain.request().newBuilder()
                                .header("User-Agent", USER_AGENT)
                                .build();
                        return chain.proceed(pedido);
                    })
                    .build();
        }
        return http;
    }

    private static Retrofit retrofit(String baseUrl) {
        return new Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(http())
                .addConverterFactory(GsonConverterFactory.create())
                .build();
    }

    /** OpenStreetMap (Overpass): localização dos ecopontos. */
    public static synchronized OverpassApi overpass() {
        if (overpass == null) {
            overpass = retrofit("https://overpass-api.de/").create(OverpassApi.class);
        }
        return overpass;
    }

    /** OSRM: cálculo do percurso a pé. */
    public static synchronized OsrmApi osrm() {
        if (osrm == null) {
            osrm = retrofit("https://routing.openstreetmap.de/").create(OsrmApi.class);
        }
        return osrm;
    }

    /** Open Food Facts: informação de embalagem a partir do código de barras. */
    public static synchronized OpenFoodFactsApi openFoodFacts() {
        if (off == null) {
            off = retrofit("https://world.openfoodfacts.org/").create(OpenFoodFactsApi.class);
        }
        return off;
    }

    /** Linha da Reciclagem (Grupo EGF): ecopontos oficiais de dezenas de municípios. */
    public static synchronized LinhaDaReciclagemApi linhaDaReciclagem() {
        if (egf == null) {
            egf = retrofit("https://linhadareciclagem.pt/").create(LinhaDaReciclagemApi.class);
        }
        return egf;
    }
}
