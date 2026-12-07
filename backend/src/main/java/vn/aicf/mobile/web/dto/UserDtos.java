package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;

import java.time.LocalDateTime;
import java.util.Set;

public final class UserDtos {

    private UserDtos() {
    }

    public record UserResponse(Long id, String username, String fullName, String email, String phone,
                               String avatarUrl, Role role,
                               @Schema(example = "Thu ngân") String roleLabel,
                               boolean active, boolean hasPassword, LocalDateTime createdAt,
                               @Schema(example = "[\"ORDER\",\"KITCHEN\",\"PAYMENT\"]") Set<Perm> permissions) {

        public static UserResponse of(User u, Set<Perm> permissions) {
            return new UserResponse(u.getId(), u.getUsername(), u.getFullName(), u.getEmail(), u.getPhone(),
                    u.getAvatarUrl(), u.getRole(), u.getRole().label(), u.isActive(), u.getPasswordHash() != null,
                    u.getCreatedAt(), permissions);
        }
    }

    public record UpdateProfileRequest(
            @NotBlank(message = "không được để trống") @Size(max = 100) String fullName,
            @NotBlank(message = "không được để trống") @Email(message = "không đúng định dạng email") String email,
            @Size(max = 20) String phone) {
    }

    public record CreateUserRequest(
            @Schema(example = "lan")
            @NotBlank(message = "không được để trống")
            @Size(min = 3, max = 40, message = "dài 3-40 ký tự")
            @Pattern(regexp = "^[a-zA-Z0-9._-]+$", message = "chỉ gồm chữ không dấu, số, dấu . _ -")
            String username,

            @Schema(example = "lan123")
            @NotBlank(message = "không được để trống")
            @Size(min = 6, max = 100, message = "dài ít nhất 6 ký tự")
            String password,

            @Schema(example = "Nguyễn Thị Lan")
            @NotBlank(message = "không được để trống") @Size(max = 100) String fullName,

            @Schema(example = "lan.nguyen@gmail.com",
                    description = "Bắt buộc: quên mật khẩu thì mật khẩu mới gửi về email này; đăng nhập bằng email hoặc Google được")
            @NotBlank(message = "không được để trống") @Email(message = "không đúng định dạng email") String email,

            @Size(max = 20) String phone,

            @Schema(description = "Quản lý chỉ tạo được CASHIER, BARISTA, WAITER, DELIVERY", example = "CASHIER")
            @NotNull(message = "chọn vai trò") Role role) {
    }

    public record AdminUpdateRequest(
            @NotBlank(message = "không được để trống") @Size(max = 100) String fullName,
            @NotBlank(message = "không được để trống") @Email(message = "không đúng định dạng email") String email,
            @Size(max = 20) String phone,
            @NotNull(message = "chọn vai trò") Role role,
            boolean active,
            @Schema(description = "Để trống = giữ nguyên mật khẩu") @Size(max = 100) String newPassword) {
    }

    public record PasswordView(@Schema(description = "Mật khẩu hiện tại; null = tài khoản tạo trước khi có chức năng này, hãy cấp lại mật khẩu")
                               String password) {
    }
}
