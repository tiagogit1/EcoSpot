package pt.ubi.ecoponto.data.remote;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import retrofit2.Call;
import retrofit2.Response;

/**
 * Pede uma consulta ao Overpass (OpenStreetMap) tentando vários servidores
 * espelho por ordem. Os servidores públicos ficam muitas vezes cheios (HTTP
 * 429/502/504), lentos ou devolvem respostas truncadas: cada um tem um limite de
 * tempo curto e, se falhar por qualquer motivo, passa-se ao seguinte.
 *
 * Classe sem Android, testada com MockWebServer (ver ClienteOverpassTest).
 */
public class ClienteOverpass {

    private final List<String> servidores;
    private final OverpassApi api;
    private final long segundosPorServidor;

    public ClienteOverpass(List<String> servidores, OverpassApi api, long segundosPorServidor) {
        this.servidores = servidores;
        this.api = api;
        this.segundosPorServidor = segundosPorServidor;
    }

    public OverpassResponse pedir(String query) throws IOException {
        IOException ultimoErro = new IOException("Nenhum servidor de ecopontos disponível");
        for (String servidor : servidores) {
            try {
                Call<OverpassResponse> pedido = api.procurar(servidor, query);
                pedido.timeout().timeout(segundosPorServidor, TimeUnit.SECONDS);
                Response<OverpassResponse> r = pedido.execute();
                if (r.isSuccessful() && r.body() != null) return r.body();
                ultimoErro = new IOException("Servidor ocupado (HTTP " + r.code() + ")");
            } catch (IOException e) {
                ultimoErro = e; // sem rede, tempo esgotado, ligação cortada
            } catch (RuntimeException e) {
                // JSON inválido ou truncado (o Gson lança JsonParseException, que não é
                // IOException): antes rebentava a thread e fechava a app.
                ultimoErro = new IOException("Resposta inválida do servidor", e);
            }
        }
        throw ultimoErro;
    }
}
