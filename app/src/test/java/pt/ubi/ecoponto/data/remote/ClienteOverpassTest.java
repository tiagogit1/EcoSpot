package pt.ubi.ecoponto.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.SocketPolicy;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Tema 4 (APIs remotas): a app tem de aguentar servidores com erro, lentos, sem
 * resposta ou com JSON inválido. Dois servidores simulados (MockWebServer) fazem de
 * espelhos do Overpass.
 */
public class ClienteOverpassTest {

    private static final String JSON_OK =
            "{\"elements\":[{\"type\":\"node\",\"id\":7,\"lat\":40.27,\"lon\":-7.5,"
                    + "\"tags\":{\"amenity\":\"recycling\",\"recycling:glass\":\"yes\"}}]}";

    private MockWebServer primeiro;
    private MockWebServer segundo;
    private ClienteOverpass cliente;

    @Before
    public void preparar() throws IOException {
        primeiro = new MockWebServer();
        segundo = new MockWebServer();
        primeiro.start();
        segundo.start();
        OverpassApi api = new Retrofit.Builder()
                .baseUrl(primeiro.url("/"))
                .client(new OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build())
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(OverpassApi.class);
        cliente = new ClienteOverpass(Arrays.asList(
                primeiro.url("/api/interpreter").toString(),
                segundo.url("/api/interpreter").toString()), api, 1);
    }

    @After
    public void fechar() throws IOException {
        primeiro.shutdown();
        segundo.shutdown();
    }

    @Test
    public void respostaNormalELida() throws IOException {
        primeiro.enqueue(new MockResponse().setBody(JSON_OK));
        OverpassResponse r = cliente.pedir("consulta");
        assertEquals(1, r.elements.size());
        assertEquals("yes", r.elements.get(0).tags.get("recycling:glass"));
        assertEquals(0, segundo.getRequestCount());
    }

    @Test
    public void erro500PassaAoServidorSeguinte() throws IOException {
        primeiro.enqueue(new MockResponse().setResponseCode(504));
        segundo.enqueue(new MockResponse().setBody(JSON_OK));
        assertEquals(1, cliente.pedir("consulta").elements.size());
        assertEquals(1, segundo.getRequestCount());
    }

    @Test
    public void servidorLentoEsgotaOTempoEPassaAoSeguinte() throws IOException {
        // Responde só ao fim de 3 s; o limite por servidor é 1 s.
        primeiro.enqueue(new MockResponse().setBody(JSON_OK).setHeadersDelay(3, TimeUnit.SECONDS));
        segundo.enqueue(new MockResponse().setBody(JSON_OK));
        long inicio = System.nanoTime();
        assertEquals(1, cliente.pedir("consulta").elements.size());
        assertTrue("devia desistir do primeiro ao fim de ~1 s",
                System.nanoTime() - inicio < TimeUnit.SECONDS.toNanos(3));
    }

    @Test
    public void jsonInvalidoNaoRebentaEPassaAoSeguinte() throws IOException {
        primeiro.enqueue(new MockResponse().setBody("{\"elements\":[{\"id\": ")); // truncado
        segundo.enqueue(new MockResponse().setBody(JSON_OK));
        assertEquals(1, cliente.pedir("consulta").elements.size());
    }

    @Test
    public void ligacaoCortadaPassaAoSeguinte() throws IOException {
        primeiro.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));
        segundo.enqueue(new MockResponse().setBody(JSON_OK));
        assertEquals(1, cliente.pedir("consulta").elements.size());
    }

    @Test
    public void todosAFalharDaIOExceptionComOUltimoErro() {
        primeiro.enqueue(new MockResponse().setResponseCode(429));
        segundo.enqueue(new MockResponse().setResponseCode(502));
        try {
            cliente.pedir("consulta");
            fail("devia lançar IOException");
        } catch (IOException e) {
            assertTrue(e.getMessage().contains("502"));
        }
    }

    @Test
    public void aConsultaEEnviadaNoCorpoDoPedido() throws Exception {
        primeiro.enqueue(new MockResponse().setBody(JSON_OK));
        cliente.pedir("[out:json];node(1);out;");
        String corpo = primeiro.takeRequest().getBody().readUtf8();
        assertTrue(corpo.startsWith("data="));
        assertTrue(corpo.contains("node%281%29"));
    }
}
