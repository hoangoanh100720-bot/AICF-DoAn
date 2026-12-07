package vn.aicf.mobile.service;

import com.google.firebase.auth.FirebaseToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.JwtService;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.firebase.FirebaseService;
import vn.aicf.mobile.web.dto.AuthDtos.AuthResponse;
import vn.aicf.mobile.web.dto.AuthDtos.ForgotPasswordResponse;
import vn.aicf.mobile.web.dto.AuthDtos.LoginRequest;
import vn.aicf.mobile.web.dto.AuthDtos.RegisterRequest;
import vn.aicf.mobile.web.dto.AuthDtos.SetupStatus;
import vn.aicf.mobile.web.dto.UserDtos.UserResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuthService {

    // Ai cũng bấm được "Quên mật khẩu" của người khác: giới hạn để không bị gửi dồn email, đổi mật khẩu liên tục
    static final Duration RESET_COOLDOWN = Duration.ofMinutes(2);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final FirebaseService firebase;
    private final NotificationService notifications;
    private final TransactionTemplate tx;
    private final PermissionService permissions;
    private final PasswordVault vault;
    private final MailService mail;
    private final Map<Long, Instant> lastReset = new ConcurrentHashMap<>();

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, FirebaseService firebase,
                       NotificationService notifications, TransactionTemplate tx, PermissionService permissions,
                       PasswordVault vault, MailService mail) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.firebase = firebase;
        this.notifications = notifications;
        this.tx = tx;
        this.permissions = permissions;
        this.vault = vault;
        this.mail = mail;
    }

    // Sai tên hay sai mật khẩu đều báo cùng một câu để người ngoài không dò được tên đăng nhập nào tồn tại.
    public AuthResponse login(LoginRequest r) {
        // tìm tài khoản trong giao dịch ngắn của repository; kiểm tra BCrypt sau khi đã trả kết nối
        User u = findByLogin(r.username())
                .filter(x -> x.getPasswordHash() != null && encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Sai tên đăng nhập / email hoặc mật khẩu"));
        if (!u.isActive()) {
            throw ApiException.forbidden("Tài khoản đã bị khóa, vui lòng liên hệ chủ quán");
        }
        return issue(u);
    }

    public SetupStatus setup() {
        return new SetupStatus(!users.existsByRole(Role.ADMIN), mail.ready());
    }

    // Chỉ người ĐẦU TIÊN tự đăng ký được, và thành chủ quán; nhân viên do chủ quán tạo ở mục Nhân viên.
    public AuthResponse register(RegisterRequest r) {
        String username = r.username().trim().toLowerCase(Locale.ROOT);
        String email = r.email().trim().toLowerCase(Locale.ROOT);
        User saved = tx.execute(s -> {
            if (users.existsByRole(Role.ADMIN)) {
                throw ApiException.forbidden("Quán đã có chủ quán. Tài khoản nhân viên do chủ quán tạo ở mục Nhân viên.");
            }
            if (users.existsByUsername(username)) {
                throw ApiException.conflict("Tên đăng nhập \"" + username + "\" đã có người dùng");
            }
            if (users.existsByEmail(email)) {
                throw ApiException.conflict("Email đã được dùng cho tài khoản khác");
            }
            User u = new User();
            u.setUsername(username);
            u.setEmail(email);
            u.setFullName(r.fullName().trim());
            u.setPhone(blankToNull(r.phone()));
            u.setRole(Role.ADMIN);
            vault.store(u, r.password());
            return users.save(u);
        });
        return issue(saved);
    }

    public ForgotPasswordResponse forgotPassword(String login) {
        User u = findByLogin(login)
                .orElseThrow(() -> ApiException.notFound("Không có tài khoản nào với tên đăng nhập / email này"));
        if (!u.isActive()) {
            throw ApiException.forbidden("Tài khoản đã bị khóa, vui lòng liên hệ chủ quán");
        }
        if (u.getEmail() == null) {
            throw ApiException.conflict("Tài khoản chưa có email: nhờ chủ quán cấp lại mật khẩu ở mục Nhân viên");
        }
        if (!mail.ready()) {
            notifyOwner(u, "Nhân viên quên mật khẩu", u.getFullName() + " (@" + u.getUsername() + ") bấm Quên mật khẩu nhưng quán "
                    + "chưa cài Gmail gửi thư. Xem hoặc cấp lại mật khẩu ở mục Nhân viên; cài Gmail ở Cài đặt → Email gửi thư.");
            throw ApiException.conflict("Quán chưa cài email gửi thư nên chưa gửi được. Đã báo chủ quán cấp lại mật khẩu cho bạn.");
        }
        Instant now = Instant.now();
        Instant prev = lastReset.put(u.getId(), now);
        if (prev != null && prev.isAfter(now.minus(RESET_COOLDOWN))) {
            lastReset.put(u.getId(), prev);
            throw ApiException.conflict("Mật khẩu mới vừa được gửi tới " + mask(u.getEmail())
                    + ". Mở hộp thư (cả mục Spam), " + RESET_COOLDOWN.toMinutes() + " phút sau mới gửi lại được.");
        }
        String password = vault.newPassword();
        try {
            mail.send(u.getEmail(), "Mật khẩu mới - " + mail.shopName(), resetMail(u, password));
        } catch (RuntimeException e) {
            lastReset.remove(u.getId(), now);
            throw e;
        }
        tx.executeWithoutResult(s -> users.findById(u.getId()).ifPresent(x -> vault.store(x, password)));
        notifyOwner(u, "Nhân viên lấy lại mật khẩu", u.getFullName() + " (@" + u.getUsername()
                + ") vừa nhận mật khẩu mới qua email " + mask(u.getEmail()) + ". Xem mật khẩu ở mục Nhân viên.");
        return new ForgotPasswordResponse(mask(u.getEmail()));
    }

    public AuthResponse loginWithFirebase(String idToken) {
        FirebaseToken token = firebase.verifyIdToken(idToken);   // gọi mạng tới Firebase, ngoài giao dịch
        String email = blankToNull(token.getEmail());
        User saved = tx.execute(s -> {
            User u = users.findByFirebaseUid(token.getUid())
                    .or(() -> email == null ? Optional.empty() : users.findByEmail(email.toLowerCase(Locale.ROOT)))
                    .orElseThrow(() -> ApiException.forbidden(
                            "Email " + (email == null ? "" : email + " ") + "chưa có tài khoản trong quán, nhờ chủ quán tạo tài khoản"));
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

    private Optional<User> findByLogin(String login) {
        String key = login.trim().toLowerCase(Locale.ROOT);
        return key.contains("@") ? users.findByEmail(key) : users.findByUsername(key);
    }

    private void notifyOwner(User about, String title, String body) {
        List<Long> owners = users.findByRoleInAndActiveTrue(Set.of(Role.ADMIN)).stream()
                .map(User::getId).filter(id -> !id.equals(about.getId())).toList();
        notifications.notifyUsers(owners, title, body, null);
    }

    private String resetMail(User u, String password) {
        return "Xin chào " + u.getFullName() + ",\n\n"
                + "Bạn (hoặc ai đó) vừa bấm \"Quên mật khẩu\" trên app " + mail.shopName() + ".\n\n"
                + "Tên đăng nhập: " + u.getUsername() + "\n"
                + "Mật khẩu mới:  " + password + "\n\n"
                + "Mật khẩu cũ không dùng được nữa. Đăng nhập xong có thể đổi mật khẩu ở mục Tôi → Đổi mật khẩu.\n"
                + "Nếu không phải bạn bấm, hãy báo chủ quán.";
    }

    static String mask(String email) {
        int at = email.indexOf('@');
        return at <= 0 ? email : email.substring(0, Math.min(2, at)) + "***" + email.substring(at);
    }

    private AuthResponse issue(User u) {
        JwtService.Issued t = jwt.issue(u);
        return new AuthResponse(t.token(), t.expiresAt(), UserResponse.of(u, permissions.of(u.getRole())));
    }

    static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
