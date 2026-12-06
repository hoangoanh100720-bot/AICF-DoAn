package vn.aicf.mobile.service;

import com.google.firebase.auth.FirebaseToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.JwtService;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.firebase.FirebaseService;
import vn.aicf.mobile.web.dto.AuthDtos.AuthResponse;
import vn.aicf.mobile.web.dto.AuthDtos.LoginRequest;
import vn.aicf.mobile.web.dto.AuthDtos.RegisterRequest;
import vn.aicf.mobile.web.dto.UserDtos.UserResponse;

import java.util.Locale;
import java.util.Optional;

/**
 * Nghiệp vụ XÁC THỰC, làm việc với GOOGLE FIREBASE AUTHENTICATION:
 * <ul>
 *   <li><b>Đăng ký</b> ({@link #register}): app tạo tài khoản email + mật khẩu trên Firebase, gửi ID token lên;
 *       backend kiểm tra token rồi tạo tài khoản THU NGÂN (CASHIER) trong bảng users và báo cho chủ quán / quản lý.</li>
 *   <li><b>Đăng nhập</b>: bằng email + mật khẩu Firebase hoặc Google ({@link #loginWithFirebase}),
 *       hoặc bằng tên đăng nhập + mật khẩu của hệ thống ({@link #login}, dùng cho tài khoản mẫu).</li>
 *   <li><b>Quên mật khẩu</b>: app gọi thẳng Firebase (sendPasswordResetEmail), Firebase gửi email đặt lại
 *       mật khẩu - backend không cần làm gì.</li>
 * </ul>
 * Mọi cách đều kết thúc bằng việc cấp JWT của hệ thống ({@link #issue}), nên các API còn lại
 * không cần quan tâm người dùng đã đăng nhập theo cách nào.
 *
 * <p>Việc CHẬM không dính tới CSDL (kiểm tra mật khẩu BCrypt ~100 ms, gọi mạng tới Firebase) làm NGOÀI
 * giao dịch; chỉ phần đọc/ghi bảng users chạy trong giao dịch ngắn ({@link TransactionTemplate}).
 * Lý do: backend chỉ dùng 1 kết nối SQLite (xem application.yml).
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final FirebaseService firebase;
    private final NotificationService notifications;
    private final TransactionTemplate tx;
    private final PermissionService permissions;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, FirebaseService firebase,
                       NotificationService notifications, TransactionTemplate tx, PermissionService permissions) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.firebase = firebase;
        this.notifications = notifications;
        this.tx = tx;
        this.permissions = permissions;
    }

    /**
     * Đăng nhập bằng tên + mật khẩu. Sai tên hay sai mật khẩu đều báo CÙNG một câu
     * để người ngoài không dò được tên đăng nhập nào có tồn tại.
     */
    public AuthResponse login(LoginRequest r) {
        // findByUsername tự chạy trong giao dịch ngắn của repository; kiểm tra BCrypt sau khi đã trả kết nối
        User u = users.findByUsername(r.username().trim().toLowerCase(Locale.ROOT))
                .filter(x -> x.getPasswordHash() != null && encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Sai tên đăng nhập hoặc mật khẩu"));
        if (!u.isActive()) {
            throw ApiException.forbidden("Tài khoản đã bị khóa, vui lòng liên hệ chủ quán");
        }
        return issue(u);
    }

    /**
     * ĐĂNG KÝ tài khoản mới bằng Firebase Authentication (email + mật khẩu):
     * <ol>
     *   <li>App gọi Firebase createUserWithEmailAndPassword -> Firebase lưu email + mật khẩu (băm phía Google).</li>
     *   <li>App gửi ID token + họ tên lên đây; backend kiểm tra token với Firebase -> lấy uid, email.</li>
     *   <li>Email đã có tài khoản trong quán (chủ quán tạo trước) -> chỉ gắn uid Firebase vào tài khoản đó.
     *       Chưa có -> tạo tài khoản NHÂN VIÊN, tên đăng nhập sinh từ email, báo cho chủ quán / quản lý
     *       (họ có thể khóa ở màn Nhân viên nếu không phải người của quán).</li>
     *   <li>Cấp JWT -> đăng ký xong là vào app luôn.</li>
     * </ol>
     */
    public AuthResponse register(RegisterRequest r) {
        FirebaseToken token = firebase.verifyIdToken(r.idToken());   // gọi mạng tới Firebase, ngoài giao dịch
        String email = blankToNull(token.getEmail());
        if (email == null) {
            throw ApiException.badRequest("Tài khoản Firebase chưa có email");
        }
        String normalized = email.toLowerCase(Locale.ROOT);
        boolean[] created = {false};
        User saved = tx.execute(s -> {
            User u = users.findByFirebaseUid(token.getUid())
                    .or(() -> users.findByEmail(normalized))
                    .orElse(null);
            if (u == null) {
                u = new User();
                u.setUsername(uniqueUsername(normalized));
                u.setEmail(normalized);
                u.setFullName(r.fullName().trim());
                u.setPhone(blankToNull(r.phone()));
                u.setRole(Role.CASHIER);   // tự đăng ký = vai trò thấp; chủ quán đổi lại ở mục Nhân viên
                created[0] = true;
            } else if (!u.isActive()) {
                throw ApiException.forbidden("Tài khoản đã bị khóa, vui lòng liên hệ chủ quán");
            }
            u.setFirebaseUid(token.getUid());
            return users.save(u);
        });
        if (created[0]) {
            notifications.notifyPerm(Perm.USER_MANAGE, saved.getId(), "Tài khoản mới đăng ký",
                    saved.getFullName() + " (" + saved.getEmail() + ") vừa tự đăng ký, vai trò Thu ngân. "
                            + "Không phải người của quán thì khóa ở mục Nhân viên.", null);
        }
        return issue(saved);
    }

    /** Tên đăng nhập sinh từ phần trước @ của email, thêm số nếu đã có người dùng: an.nguyen, an.nguyen2... */
    private String uniqueUsername(String email) {
        String base = email.substring(0, email.indexOf('@')).replaceAll("[^a-z0-9._-]", "");
        if (base.isBlank()) {
            base = "nhanvien";
        }
        String name = base;
        for (int i = 2; users.existsByUsername(name); i++) {
            name = base + i;
        }
        return name;
    }

    /**
     * Đăng nhập qua Firebase (email + mật khẩu, hoặc Google):
     * <ol>
     *   <li>Kiểm tra ID token với Firebase -> lấy uid, email, ảnh.</li>
     *   <li>Tìm tài khoản theo firebase_uid; chưa có thì theo EMAIL mà chủ quán đã nhập khi tạo tài khoản.</li>
     *   <li>Không có tài khoản nào khớp -> từ chối (403): người lạ không tự vào được app của quán.</li>
     *   <li>Cấp JWT của hệ thống.</li>
     * </ol>
     */
    public AuthResponse loginWithFirebase(String idToken) {
        FirebaseToken token = firebase.verifyIdToken(idToken);   // gọi mạng tới Firebase, ngoài giao dịch
        String email = blankToNull(token.getEmail());
        User saved = tx.execute(s -> {
            User u = users.findByFirebaseUid(token.getUid())
                    .or(() -> email == null ? Optional.empty() : users.findByEmail(email.toLowerCase(Locale.ROOT)))
                    .orElseThrow(() -> ApiException.forbidden(
                            "Email " + (email == null ? "" : email + " ") + "chưa có tài khoản trong quán, hãy bấm Đăng ký"));
            if (!u.isActive()) {
                throw ApiException.forbidden("Tài khoản đã bị khóa, vui lòng liên hệ chủ quán");
            }
            u.setFirebaseUid(token.getUid());
            if (u.getAvatarUrl() == null) {
                u.setAvatarUrl(token.getPicture());
            }
            return users.save(u);
        });
        return issue(saved);
    }

    private AuthResponse issue(User u) {
        JwtService.Issued t = jwt.issue(u);
        return new AuthResponse(t.token(), t.expiresAt(), UserResponse.of(u, permissions.of(u.getRole())));
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
