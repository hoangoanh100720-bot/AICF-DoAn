package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.AuthService;
import vn.aicf.mobile.web.dto.AuthDtos.RegisterRequest;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import vn.aicf.mobile.web.dto.AuthDtos.AuthResponse;
import vn.aicf.mobile.web.dto.AuthDtos.FirebaseLoginRequest;
import vn.aicf.mobile.web.dto.AuthDtos.ForgotPasswordRequest;
import vn.aicf.mobile.web.dto.AuthDtos.ForgotPasswordResponse;
import vn.aicf.mobile.web.dto.AuthDtos.LoginRequest;
import vn.aicf.mobile.web.dto.AuthDtos.SetupStatus;

@Tag(name = "01. Xác thực", description = "Tạo tài khoản chủ quán (1 lần đầu), đăng nhập bằng tên đăng nhập / email + mật khẩu "
        + "hoặc Google (Firebase), quên mật khẩu gửi mật khẩu mới qua email; nhận JWT")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Đăng nhập bằng tên đăng nhập hoặc email + mật khẩu",
            description = "username = tên đăng nhập hoặc email. Tài khoản mẫu (chạy với APP_SEED_DEMO=true): chu/chu123 (chủ quán), "
                    + "quanly/quanly123 (quản lý), nhanvien/nhanvien123 (nhân viên). "
                    + "Chép giá trị token rồi bấm nút Authorize ở đầu trang.")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @GetMapping("/setup")
    @SecurityRequirements
    @Operation(summary = "Quán đã có chủ quán chưa (needsOwner) và đã cài Gmail gửi thư chưa (mailReady)")
    public SetupStatus setup() {
        return auth.setup();
    }

    @PostMapping("/register")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo tài khoản CHỦ QUÁN (chỉ khi quán chưa có chủ quán)",
            description = "Người đầu tiên đăng ký thành chủ quán (ADMIN) và nhận JWT. Đã có chủ quán -> 403: "
                    + "nhân viên do chủ quán tạo ở POST /api/users (email bắt buộc).")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @PostMapping("/forgot-password")
    @SecurityRequirements
    @Operation(summary = "Quên mật khẩu: gửi mật khẩu mới về email của tài khoản",
            description = "login = tên đăng nhập hoặc email. Máy chủ tạo mật khẩu mới, gửi qua Gmail của quán "
                    + "(Cài đặt → Email gửi thư), báo chủ quán. Mỗi tài khoản 2 phút mới gửi lại được.")
    public ForgotPasswordResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return auth.forgotPassword(request.login());
    }

    @PostMapping("/firebase")
    @SecurityRequirements
    @Operation(summary = "Đăng nhập Firebase (email + mật khẩu hoặc Google): gửi ID token, nhận JWT của hệ thống",
            description = "Email chưa có tài khoản trong quán -> 403 (nhờ chủ quán tạo tài khoản với email đó).")
    public AuthResponse firebase(@Valid @RequestBody FirebaseLoginRequest request) {
        return auth.loginWithFirebase(request.idToken());
    }
}
