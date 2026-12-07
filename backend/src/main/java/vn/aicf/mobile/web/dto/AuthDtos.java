package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @Schema(example = "nhanvien", description = "Tên đăng nhập hoặc email của tài khoản")
            @NotBlank(message = "không được để trống") String username,
            @Schema(example = "nhanvien123") @NotBlank(message = "không được để trống") String password) {
    }

    public record FirebaseLoginRequest(
            @Schema(description = "ID token Firebase lấy sau khi đăng nhập trên app")
            @NotBlank(message = "thiếu idToken") String idToken) {
    }

    public record RegisterRequest(
            @Schema(example = "Nguyễn Văn An") @NotBlank(message = "không được để trống") @Size(max = 100) String fullName,
            @Schema(example = "chuquan")
            @NotBlank(message = "không được để trống")
            @Size(min = 3, max = 40, message = "dài 3-40 ký tự")
            @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "chỉ gồm chữ không dấu, số, dấu . _ -")
            String username,
            @Schema(example = "an.chuquan@gmail.com")
            @NotBlank(message = "không được để trống") @Email(message = "không đúng định dạng email") String email,
            @Schema(example = "0901234567") @Size(max = 20) String phone,
            @Schema(example = "an12345")
            @NotBlank(message = "không được để trống") @Size(min = 6, max = 100, message = "dài ít nhất 6 ký tự") String password) {
    }

    public record SetupStatus(
            @Schema(description = "true = quán chưa có chủ quán: màn Đăng nhập hiện nút tạo tài khoản chủ quán") boolean needsOwner,
            @Schema(description = "true = đã cài Gmail gửi thư, Quên mật khẩu gửi được email") boolean mailReady) {
    }

    public record ForgotPasswordRequest(
            @Schema(example = "nhanvien", description = "Tên đăng nhập hoặc email")
            @NotBlank(message = "nhập tên đăng nhập hoặc email") String login) {
    }

    public record ForgotPasswordResponse(@Schema(example = "ng***@gmail.com") String sentTo) {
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
