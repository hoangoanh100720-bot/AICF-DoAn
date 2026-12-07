package vn.aicf.mobile.api;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import vn.aicf.mobile.model.Account;

public interface AuthApi {

    @POST("api/auth/login")
    Call<Account.AuthResponse> login(@Body Map<String, Object> body);

    @GET("api/auth/setup")
    Call<Account.Setup> setup();

    @POST("api/auth/register")
    Call<Account.AuthResponse> register(@Body Map<String, Object> body);

    @POST("api/auth/forgot-password")
    Call<Account.SentTo> forgotPassword(@Body Map<String, Object> body);

    @GET("api/users/me")
    Call<Account.User> me();

    @PUT("api/users/me")
    Call<Account.User> updateMe(@Body Map<String, Object> body);

    @PUT("api/users/me/password")
    Call<Void> changePassword(@Body Map<String, Object> body);

    @GET("api/users")
    Call<List<Account.User>> users();

    @POST("api/users")
    Call<Account.User> createUser(@Body Map<String, Object> body);

    @PUT("api/users/{id}")
    Call<Account.User> updateUser(@Path("id") long id, @Body Map<String, Object> body);

    @GET("api/users/{id}/password")
    Call<Account.PasswordView> password(@Path("id") long id);

    @GET("api/permissions")
    Call<Account.PermMatrix> permissions();

    @PUT("api/permissions/{role}")
    Call<Account.RolePerms> savePermissions(@Path("role") String role, @Body Map<String, Object> body);

    @POST("api/permissions/reset")
    Call<Account.PermMatrix> resetPermissions();
}
