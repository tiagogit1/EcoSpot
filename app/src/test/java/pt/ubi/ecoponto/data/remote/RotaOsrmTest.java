package pt.ubi.ecoponto.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import pt.ubi.ecoponto.data.model.Rota;
import pt.ubi.ecoponto.data.repo.EcopontoRepository;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/** Rota a pé (OSRM): pedido, conversão de coordenadas e erros. */
public class RotaOsrmTest {

    private MockWebServer servidor;
    private OsrmApi api;

    @Before
    public void preparar() throws IOException {
        servidor = new MockWebServer();
        servidor.start();
        api = new Retrofit.Builder().baseUrl(servidor.url("/"))
                .addConverterFactory(GsonConverterFactory.create()).build().create(OsrmApi.class);
    }

    @After
    public void fechar() throws IOException {
        servidor.shutdown();
    }

    @Test
    public void converteLonLatParaLatLon() throws Exception {
        servidor.enqueue(new MockResponse().setBody("{\"code\":\"Ok\",\"routes\":[{\"distance\":262.0,"
                + "\"duration\":180.0,\"geometry\":{\"coordinates\":[[-7.4975,40.2717],[-7.4979,40.2724]]}}]}"));
        Response<OsrmResponse> r = api.rota("-7.4975,40.2717;-7.4979,40.2724").execute();
        Rota rota = EcopontoRepository.deOsrm(r.body(), r.code());

        assertEquals(262.0, rota.distanciaMetros, 0.01);
        assertEquals(2, rota.pontos.size());
        assertEquals(40.2717, rota.pontos.get(0)[0], 1e-9); // latitude primeiro
        assertEquals(-7.4975, rota.pontos.get(0)[1], 1e-9);
        assertEquals("/routed-foot/route/v1/driving/-7.4975,40.2717;-7.4979,40.2724"
                + "?overview=full&geometries=geojson", servidor.takeRequest().getPath());
    }

    @Test
    public void semRotaDaIOException() throws Exception {
        servidor.enqueue(new MockResponse().setBody("{\"code\":\"NoRoute\",\"routes\":[]}"));
        Response<OsrmResponse> r = api.rota("0,0;1,1").execute();
        try {
            EcopontoRepository.deOsrm(r.body(), r.code());
            fail("devia lançar IOException");
        } catch (IOException esperado) {
            // a app mostra "Não foi possível calcular a rota"
        }
    }
}
