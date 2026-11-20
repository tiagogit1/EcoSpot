package pt.ubi.ecoponto.data.remote;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;

public interface OpenFoodFactsApi {
    @GET("api/v2/product/{codigo}.json?fields=product_name,packaging,packaging_tags,packaging_text")
    Call<OffResponse> produto(@Path("codigo") String codigo);
}
