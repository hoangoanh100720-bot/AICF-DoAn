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

/**
 * API XÁC THỰC (không cần đăng nhập).
 * <pre>
 *   POST /api/auth/register   đăng ký bằng Firebase (email + mật khẩu)  -> 201 + token | 401 | 403 (bị khóa) | 503
 *   POST /api/auth/firebase   đăng nhập Firebase (email hoặc Google)    -> 200 + token | 401 | 403 (chưa đăng ký) | 503
 *   POST /api/auth/login      đăng nhập tên + mật khẩu của hệ thống     -> 200 + token | 401 | 403 (bị khóa)
 * </pre>
 * Quên mật khẩu không cần API: app gọi thẳng Firebase sendPasswordResetEmail, Firebase gửi email đặt lại mật khẩu.
 * Controller chỉ nhận request, kiểm tra dữ liệu (@Valid) rồi giao cho Service - không chứa nghiệp vụ.
 *
 * <p>Các chú thích dành cho SWAGGER (chỉ ảnh hưởng trang tài liệu /swagger-ui.html, không đổi cách API chạy):
 * <ul>
 *   <li>{@code @Tag} đặt trên lớp: tên NHÓM chứa các API của controller này trên trang Swagger.</li>
 *   <li>{@code @Operation(summary = ...)} đặt trên từng hàm: dòng mô tả hiện cạnh đường dẫn API.</li>
 *   <li>{@code @SecurityRequirements()} rỗng: API này không cần token (Swagger bỏ biểu tượng ổ khóa).</li>
 * </ul>
 * Mọi controller khác dùng cùng cách này (xem giải thích đầy đủ ở config/OpenApiConfig.java).
 */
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
    // Swagger: dòng mô tả hiện cạnh "POST /api/auth/login"; thư viện tự đọc thêm kiểu dữ liệu
    // LoginRequest (các trường + điều kiện @NotBlank) để vẽ mẫu JSON cần gửi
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
