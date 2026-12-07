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
import vn.aicf.mobile.model.Shop;

public interface ShopApi {

    @GET("api/shop")
    Call<Shop.Info> shop();

    @PUT("api/settings/shop")
    Call<Shop.Info> saveShop(@Body Map<String, Object> body);

    @GET("api/settings/bank")
    Call<Shop.Bank> bank();

    @PUT("api/settings/bank")
    Call<Shop.Bank> saveBank(@Body Map<String, Object> body);

    @GET("api/settings/sepay")
    Call<Shop.SePay> sepay();

    @PUT("api/settings/sepay")
    Call<Shop.SePay> saveSepay(@Body Map<String, Object> body);

    @GET("api/settings/mail")
    Call<Shop.Mail> mail();

    @PUT("api/settings/mail")
    Call<Shop.Mail> saveMail(@Body Map<String, Object> body);

    @GET("api/settings/ai")
    Call<Shop.Ai> ai();

    @PUT("api/settings/ai")
    Call<Shop.Ai> saveAi(@Body Map<String, Object> body);

    @GET("api/notifications")
    Call<List<Shop.Notice>> notifications();

    @GET("api/notifications/unread-count")
    Call<Shop.Unread> unread();

    @POST("api/notifications/{id}/read")
    Call<Void> markRead(@Path("id") long id);

    @POST("api/notifications/read-all")
    Call<Void> readAll();

    @POST("api/devices")
    Call<Void> registerDevice(@Body Map<String, Object> body);

    @DELETE("api/devices")
    Call<Void> unregisterDevice(@Query("token") String token);
}
