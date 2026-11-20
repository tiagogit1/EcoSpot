package pt.ubi.ecoponto.data.remote;

import retrofit2.Call;
import retrofit2.http.Field;
import retrofit2.http.FormUrlEncoded;
import retrofit2.http.POST;
import retrofit2.http.Url;

public interface OverpassApi {
    /** O URL é dinâmico (@Url) para se poder alternar entre servidores espelho. */
    @FormUrlEncoded
    @POST
    Call<OverpassResponse> procurar(@Url String servidor, @Field("data") String query);
}
