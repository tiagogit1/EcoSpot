package pt.ubi.ecoponto.data.remote;

import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Path;

public interface OpenFoodFactsApi {
    /** Só os campos usados: nome e embalagem (texto, materiais e partes). */
    @GET("api/v2/product/{codigo}.json?fields=product_name,product_name_pt,generic_name,brands,"
            + "packaging,packaging_tags,packaging_text,packaging_materials_tags,packagings")
    Call<OffResponse> produto(@Path("codigo") String codigo);
}
