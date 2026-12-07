package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import vn.aicf.mobile.web.dto.AuthDtos.LoginRequest;

@Tag(name = "01. Xác thực", description = "Đăng ký / đăng nhập bằng Google Firebase Authentication hoặc tên đăng nhập + mật khẩu, nhận JWT")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Đăng nhập bằng tên đăng nhập + mật khẩu",
            description = "Tài khoản mẫu: chu/chu123 (chủ quán), quanly/quanly123 (quản lý), nhanvien/nhanvien123 (nhân viên). "
                    + "Chép giá trị token rồi bấm nút Authorize ở đầu trang.")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return auth.login(request);
    }

    @PostMapping("/register")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đăng ký: gửi Firebase ID token (sau khi tạo tài khoản email + mật khẩu trên Firebase) + họ tên",
            description = "Tạo tài khoản Thu ngân (CASHIER) và trả JWT. Email đã có tài khoản thì chỉ liên kết với Firebase.")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return auth.register(request);
    }

    @PostMapping("/firebase")
    @SecurityRequirements
    @Operation(summary = "Đăng nhập Firebase (email + mật khẩu hoặc Google): gửi ID token, nhận JWT của hệ thống",
            description = "Email chưa có tài khoản trong quán -> 403 (hãy đăng ký trước).")
    public AuthResponse firebase(@Valid @RequestBody FirebaseLoginRequest request) {
        return auth.loginWithFirebase(request.idToken());
    }
}
