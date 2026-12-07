package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;
import vn.aicf.mobile.model.Shop;

public interface ReportApi {

    @GET("api/stats/dashboard")
    Call<Shop.Dashboard> dashboard(@Query("date") String date);

    @GET("api/stats/operations")
    Call<Shop.Operations> operations();

    @GET("api/chat/status")
    Call<Shop.ChatStatus> chatStatus();

    @GET("api/chat")
    Call<List<Shop.ChatMessage>> chatHistory(@Query("limit") int limit);

    @POST("api/chat")
    Call<Shop.ChatReply> ask(@Body Map<String, Object> body);

    @DELETE("api/chat")
    Call<Void> clearChat();
}
