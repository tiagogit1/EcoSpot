package pt.ubi.ecoponto.data.remote;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Headers;

/**
 * Serviço usado pelo localizador público "Ecopontos e Ecocentros" da Linha da
 * Reciclagem (https://linhadareciclagem.pt). Não é uma API documentada: se
 * mudar, a app continua com a cache local e com o OpenStreetMap.
 */
public interface LinhaDaReciclagemApi {
    @Headers("X-Requested-With: XMLHttpRequest")
    @GET("umbraco/Surface/LinhaReciclagemForms/GetEcopoints")
    Call<EgfResponse> ecopontos();
}
