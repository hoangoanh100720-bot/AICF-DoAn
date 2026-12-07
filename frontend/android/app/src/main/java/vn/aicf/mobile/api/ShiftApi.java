package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;
import vn.aicf.mobile.model.Cash;

public interface ShiftApi {

    @GET("api/shifts/current")
    Call<Cash.Shift> current();

    @POST("api/shifts/open")
    Call<Cash.Shift> open(@Body Map<String, Object> body);

    @POST("api/shifts/current/entries")
    Call<Cash.Shift> addEntry(@Body Map<String, Object> body);

    @POST("api/shifts/current/close")
    Call<Cash.Shift> close(@Body Map<String, Object> body);

    @GET("api/shifts")
    Call<List<Cash.Shift>> history(@Query("limit") int limit);

    @GET("api/shifts/{id}")
    Call<Cash.Shift> get(@Path("id") long id);
}
