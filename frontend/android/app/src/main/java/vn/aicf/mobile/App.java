package vn.aicf.mobile;

import android.app.Application;
import android.content.Intent;

import vn.aicf.mobile.db.Session;
import vn.aicf.mobile.ui.auth.LoginActivity;
import vn.aicf.mobile.ui.system.PushService;

public class App extends Application {

    private static App instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Session.init(this);
        PushService.createChannel(this);
    }

    public static App get() {
        return instance;
    }

    public static void backToLogin(String message) {
        Session.signOut();
        Intent i = new Intent(instance, LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("message", message);
        instance.startActivity(i);
    }
}
