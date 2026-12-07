package vn.aicf.mobile.db;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;

import vn.aicf.mobile.model.Account;

public final class Session {

    // 10.0.2.2 là máy tính đang chạy máy ảo Android; chạy trên điện thoại thật thì đổi thành IP máy tính cùng Wi-Fi
    public static final String SERVER = "http://10.0.2.2:8090";

    private static final Gson GSON = new Gson();
    private static SharedPreferences prefs;
    private static Account.User user;

    private Session() {
    }

    public static void init(Context context) {
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE);
        String json = prefs.getString("user", null);
        user = json == null ? null : GSON.fromJson(json, Account.User.class);
    }

    public static String serverUrl() {
        return SERVER;
    }

    public static String token() {
        return prefs.getString("token", null);
    }

    public static boolean loggedIn() {
        return token() != null && user != null;
    }

    public static Account.User user() {
        return user;
    }

    public static void signIn(Account.AuthResponse auth) {
        prefs.edit().putString("token", auth.token).apply();
        setUser(auth.user);
    }

    public static void setUser(Account.User u) {
        user = u;
        prefs.edit().putString("user", GSON.toJson(u)).apply();
    }

    public static void signOut() {
        user = null;
        prefs.edit().remove("token").remove("user").apply();
    }

    public static boolean isAdmin() {
        return user != null && "ADMIN".equals(user.role);
    }

    public static boolean can(String... perms) {
        if (user == null) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        for (String p : perms) {
            if (user.permissions != null && user.permissions.contains(p)) {
                return true;
            }
        }
        return false;
    }

    public static String pushToken() {
        return prefs.getString("push_token", null);
    }

    public static void setPushToken(String token) {
        prefs.edit().putString("push_token", token).apply();
    }
}
