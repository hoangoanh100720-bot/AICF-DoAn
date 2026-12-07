package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;
import vn.aicf.mobile.model.Stock;

public interface StockApi {

    @GET("api/ingredients")
    Call<List<Stock.Ingredient>> ingredients();

    @POST("api/ingredients")
    Call<Stock.Ingredient> createIngredient(@Body Map<String, Object> body);

    @PUT("api/ingredients/{id}")
    Call<Stock.Ingredient> updateIngredient(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/ingredients/{id}")
    Call<Void> deleteIngredient(@Path("id") long id);

    @POST("api/ingredients/{id}/import")
    Call<Stock.Ingredient> importStock(@Path("id") long id, @Body Map<String, Object> body);

    @POST("api/ingredients/{id}/adjust")
    Call<Stock.Ingredient> adjust(@Path("id") long id, @Body Map<String, Object> body);

    @GET("api/ingredients/movements")
    Call<List<Stock.Movement>> movements(@Query("ingredientId") Long ingredientId, @Query("limit") int limit);

    @GET("api/ingredients/forecast")
    Call<Stock.Forecast> forecast();

    @GET("api/products/{id}/recipe")
    Call<Stock.Recipe> recipe(@Path("id") long productId);

    @PUT("api/products/{id}/recipe")
    Call<Stock.Recipe> saveRecipe(@Path("id") long productId, @Body Map<String, Object> body);
}
