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
import vn.aicf.mobile.model.Hr;

public interface HrApi {

    @GET("api/attendance/today")
    Call<Hr.Today> today();

    @POST("api/attendance/check-in")
    Call<Hr.Today> checkIn();

    @POST("api/attendance/break")
    Call<Hr.Today> toggleBreak();

    @POST("api/attendance/check-out")
    Call<Hr.Today> checkOut();

    @GET("api/attendance/month")
    Call<Hr.MonthReport> month(@Query("month") String month, @Query("userId") Long userId);

    @GET("api/attendance/rates")
    Call<Map<String, Long>> rates();

    @PUT("api/attendance/rates")
    Call<Map<String, Long>> saveRates(@Body Map<String, Object> body);

    @GET("api/hr/schedule")
    Call<List<Hr.Schedule>> schedule(@Query("from") String from, @Query("to") String to);

    @PUT("api/hr/schedule")
    Call<Hr.Schedule> saveSchedule(@Body Map<String, Object> body);

    @DELETE("api/hr/schedule/{id}")
    Call<Void> deleteSchedule(@Path("id") long id);

    @POST("api/hr/schedule/copy-week")
    Call<Hr.CopyResult> copyWeek(@Body Map<String, Object> body);

    @GET("api/hr/requests/mine")
    Call<List<Hr.Request>> myRequests();

    @POST("api/hr/requests")
    Call<Hr.Request> createRequest(@Body Map<String, Object> body);

    @POST("api/hr/requests/{id}/cancel")
    Call<Hr.Request> cancelRequest(@Path("id") long id);

    @GET("api/hr/requests")
    Call<List<Hr.Request>> inbox(@Query("status") String status);

    @POST("api/hr/requests/{id}/decide")
    Call<Hr.Request> decide(@Path("id") long id, @Body Map<String, Object> body);
}
