package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import vn.aicf.mobile.model.Menu;

public interface MenuApi {

    @GET("api/categories")
    Call<List<Menu.Category>> categories();

    @POST("api/categories")
    Call<Menu.Category> createCategory(@Body Map<String, Object> body);

    @PUT("api/categories/{id}")
    Call<Menu.Category> updateCategory(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/categories/{id}")
    Call<Void> deleteCategory(@Path("id") long id);

    @GET("api/products")
    Call<List<Menu.Product>> products();

    @POST("api/products")
    Call<Menu.Product> createProduct(@Body Map<String, Object> body);

    @PUT("api/products/{id}")
    Call<Menu.Product> updateProduct(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/products/{id}")
    Call<Void> deleteProduct(@Path("id") long id);

    @Multipart
    @POST("api/products/{id}/image")
    Call<Menu.Product> uploadImage(@Path("id") long id, @Part MultipartBody.Part file);

    @GET("api/product-options")
    Call<List<Menu.Option>> options();

    @POST("api/product-options")
    Call<Menu.Option> createOption(@Body Map<String, Object> body);

    @PUT("api/product-options/{id}")
    Call<Menu.Option> updateOption(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/product-options/{id}")
    Call<Void> deleteOption(@Path("id") long id);

    @GET("api/tables")
    Call<List<Menu.Table>> tables();

    @POST("api/tables")
    Call<Menu.Table> createTable(@Body Map<String, Object> body);

    @PUT("api/tables/{id}")
    Call<Menu.Table> updateTable(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/tables/{id}")
    Call<Void> deleteTable(@Path("id") long id);
}
