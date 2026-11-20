package pt.ubi.ecoponto.data.remote;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;

public interface OsrmApi {
    /** coords = "lonOrigem,latOrigem;lonDestino,latDestino" */
    @GET("routed-foot/route/v1/driving/{coords}?overview=full&geometries=geojson")
    Call<OsrmResponse> rota(@Path(value = "coords", encoded = true) String coords);
}
