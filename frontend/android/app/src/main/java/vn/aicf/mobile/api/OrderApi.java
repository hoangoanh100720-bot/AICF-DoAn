package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;
import vn.aicf.mobile.model.Orders;

public interface OrderApi {

    @POST("api/orders")
    Call<Orders.Order> create(@Body Map<String, Object> body);

    @GET("api/orders/active")
    Call<List<Orders.Order>> active();

    @GET("api/orders")
    Call<List<Orders.Order>> ofDay(@Query("date") String date);

    @GET("api/orders/{id}")
    Call<Orders.Order> get(@Path("id") long id);

    @POST("api/orders/{id}/items")
    Call<Orders.Order> addItems(@Path("id") long id, @Body Map<String, Object> body);

    @DELETE("api/orders/{id}/items/{itemId}")
    Call<Orders.Order> removeItem(@Path("id") long id, @Path("itemId") long itemId);

    @PATCH("api/orders/{id}/status")
    Call<Orders.Order> setStatus(@Path("id") long id, @Body Map<String, Object> body);

    @POST("api/orders/{id}/pay")
    Call<Orders.Order> pay(@Path("id") long id, @Body Map<String, Object> body);

    @GET("api/orders/{id}/vietqr")
    Call<Orders.VietQr> vietQr(@Path("id") long id);

    @POST("api/payments/sepay/check/{id}")
    Call<Orders.PayCheck> sepayCheck(@Path("id") long id);
}
