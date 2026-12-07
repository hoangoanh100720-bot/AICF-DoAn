package vn.aicf.mobile.service.firebase;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import com.google.firebase.messaging.FirebaseMessaging;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AppProperties;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Service
public class FirebaseService {

    private final AppProperties props;
    private FirebaseApp app;

    public FirebaseService(AppProperties props) {
        this.props = props;
    }

    @PostConstruct
    void init() {
        String file = props.firebase() == null ? null : props.firebase().credentialsFile();
        if (file == null || file.isBlank() || !Files.isRegularFile(Path.of(file))) {
            log.info("Firebase: CHƯA cấu hình (không thấy file '{}'). Tắt đăng nhập Google + thông báo đẩy.", file);
            return;
        }
        try (InputStream in = Files.newInputStream(Path.of(file))) {
            GoogleCredentials credentials = GoogleCredentials.fromStream(in);
            FirebaseOptions.Builder builder = FirebaseOptions.builder().setCredentials(credentials);
            if (credentials instanceof ServiceAccountCredentials sa) {
                builder.setProjectId(sa.getProjectId());
            }
            FirebaseOptions options = builder.build();
            // Tránh lỗi "FirebaseApp đã tồn tại" khi Spring khởi động lại context (vd. trong test)
            app = FirebaseApp.getApps().isEmpty() ? FirebaseApp.initializeApp(options) : FirebaseApp.getInstance();
            log.info("Firebase: đã kết nối dự án '{}'", app.getOptions().getProjectId());
        } catch (Exception e) {
            log.error("Firebase: file '{}' không hợp lệ, tắt tính năng Firebase: {}", file, e.getMessage());
            app = null;
        }
    }

    public boolean isEnabled() {
        return app != null;
    }

    public FirebaseToken verifyIdToken(String idToken) {
        if (!isEnabled()) {
            throw ApiException.unavailable("Máy chủ chưa cấu hình Firebase nên chưa đăng nhập / đăng ký bằng email được");
        }
        try {
            return FirebaseAuth.getInstance(app).verifyIdToken(idToken);
        } catch (FirebaseAuthException e) {
            throw ApiException.unauthorized("Phiên đăng nhập Firebase không hợp lệ hoặc đã hết hạn, vui lòng thử lại");
        }
    }

    public FirebaseMessaging messaging() {
        return FirebaseMessaging.getInstance(app);
    }
}
