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

    // Sai tên hay sai mật khẩu đều báo cùng một câu để người ngoài không dò được tên đăng nhập nào tồn tại.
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
                u.setRole(Role.CASHIER);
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
