package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @Schema(example = "nhanvien") @NotBlank(message = "không được để trống") String username,
            @Schema(example = "nhanvien123") @NotBlank(message = "không được để trống") String password) {
    }

    public record FirebaseLoginRequest(
            @Schema(description = "ID token Firebase lấy sau khi đăng nhập trên app")
            @NotBlank(message = "thiếu idToken") String idToken) {
    }

    public record RegisterRequest(
            @Schema(description = "ID token Firebase lấy ngay sau createUserWithEmailAndPassword")
            @NotBlank(message = "thiếu idToken") String idToken,
            @Schema(example = "Nguyễn Văn An") @NotBlank(message = "không được để trống") @Size(max = 100) String fullName,
            @Schema(example = "0901234567") @Size(max = 20) String phone) {
    }

    public record AuthResponse(
            @Schema(description = "JWT, gửi kèm header Authorization: Bearer <token>") String token,
            Instant expiresAt,
            UserDtos.UserResponse user) {
    }

    public record ChangePasswordRequest(
            @Schema(description = "Bắt buộc nếu tài khoản đã có mật khẩu") String currentPassword,
            @NotBlank(message = "không được để trống")
            @Size(min = 6, max = 100, message = "dài ít nhất 6 ký tự")
            String newPassword) {
    }
}
