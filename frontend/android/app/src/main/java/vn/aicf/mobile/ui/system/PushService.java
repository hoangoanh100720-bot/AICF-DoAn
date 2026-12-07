package vn.aicf.mobile.ui.system;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import vn.aicf.mobile.R;
import vn.aicf.mobile.api.ApiClient;
import vn.aicf.mobile.db.Session;

// Thông báo đẩy Firebase (FCM): máy chủ gửi khi có đơn mới, đồ pha xong, đơn bị hủy...
public class PushService extends FirebaseMessagingService {

    private static final String CHANNEL = "orders";

    public static void createChannel(Context c) {
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Đơn hàng & nhắc việc", NotificationManager.IMPORTANCE_HIGH);
        c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    public static void register(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        if (FirebaseApp.getApps(activity).isEmpty()) {
            return;
        }
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(PushService::sendToken);
    }

    public static void unregister(Runnable then) {
        String token = Session.pushToken();
        if (token == null) {
            then.run();
            return;
        }
        ApiClient.send(ApiClient.shop().unregisterDevice(token), ok -> then.run(), (m, s) -> then.run());
    }

    private static void sendToken(String token) {
        if (!Session.loggedIn()) {
            return;
        }
        Session.setPushToken(token);
        ApiClient.send(ApiClient.shop().registerDevice(ApiClient.body("token", token, "platform", "ANDROID")), ok -> { }, (m, s) -> { });
    }

    @Override
    public void onNewToken(@NonNull String token) {
        sendToken(token);
    }

    // App đang mở thì Android không tự hiện thông báo, phải tự dựng
    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        RemoteMessage.Notification n = message.getNotification();
        if (n != null) {
            show(this, n.getTitle(), n.getBody());
        }
    }

    private static void show(Context c, String title, String body) {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && Build.VERSION.SDK_INT >= 33) {
            return;
        }
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, NotificationsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(open);
        NotificationManagerCompat.from(c).notify((int) (System.currentTimeMillis() % Integer.MAX_VALUE), b.build());
    }
}
