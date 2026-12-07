package vn.aicf.mobile.api;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.SocketTimeoutException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import vn.aicf.mobile.App;
import vn.aicf.mobile.db.Session;

public final class ApiClient {

    public interface Ok<T> {
        void on(T data);
    }

    public interface Fail {
        void on(String message, int status);
    }

    private static Retrofit retrofit;
    private static String builtFor;

    private ApiClient() {
    }

    public static AuthApi auth() {
        return retrofit().create(AuthApi.class);
    }

    public static MenuApi menu() {
        return retrofit().create(MenuApi.class);
    }

    public static OrderApi order() {
        return retrofit().create(OrderApi.class);
    }

    public static StockApi stock() {
        return retrofit().create(StockApi.class);
    }

    public static HrApi hr() {
        return retrofit().create(HrApi.class);
    }

    public static ShiftApi shift() {
        return retrofit().create(ShiftApi.class);
    }

    public static ShopApi shop() {
        return retrofit().create(ShopApi.class);
    }

    public static ReportApi report() {
        return retrofit().create(ReportApi.class);
    }

    public static Map<String, Object> body(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    public static <T> void send(Call<T> call, Ok<T> ok, Fail fail) {
        call.enqueue(new Callback<T>() {
            @Override
            public void onResponse(Call<T> c, Response<T> res) {
                if (res.isSuccessful()) {
                    ok.on(res.body());
                    return;
                }
                if (res.code() == 401 && Session.loggedIn()) {
                    App.backToLogin("Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.");
                    return;
                }
                fail.on(errorMessage(res), res.code());
            }

            @Override
            public void onFailure(Call<T> c, Throwable t) {
                if (c.isCanceled()) {
                    return;
                }
                fail.on(t instanceof SocketTimeoutException
                        ? "Máy chủ phản hồi quá lâu, vui lòng thử lại"
                        : "Không kết nối được máy chủ. Kiểm tra mạng hoặc địa chỉ máy chủ.", 0);
            }
        });
    }

    private static String errorMessage(Response<?> res) {
        try {
            JsonObject json = JsonParser.parseString(res.errorBody().string()).getAsJsonObject();
            return json.get("message").getAsString();
        } catch (Exception e) {
            return "Lỗi " + res.code();
        }
    }

    private static synchronized Retrofit retrofit() {
        String url = Session.serverUrl() + "/";
        if (retrofit == null || !url.equals(builtFor)) {
            // Trợ lý AI có thể trả lời chậm nên cho chờ tới 60 giây
            OkHttpClient http = new OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS)
                    .addInterceptor(chain -> {
                        Request.Builder req = chain.request().newBuilder();
                        String token = Session.token();
                        if (token != null) {
                            req.header("Authorization", "Bearer " + token);
                        }
                        return chain.proceed(req.build());
                    })
                    .build();
            retrofit = new Retrofit.Builder()
                    .baseUrl(url)
                    .client(http)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
            builtFor = url;
        }
        return retrofit;
    }
}
