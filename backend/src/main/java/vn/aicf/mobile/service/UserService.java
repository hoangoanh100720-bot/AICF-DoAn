package vn.aicf.mobile.service;

import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.web.dto.AuthDtos.ChangePasswordRequest;
import vn.aicf.mobile.web.dto.UserDtos.AdminUpdateRequest;
import vn.aicf.mobile.web.dto.UserDtos.CreateUserRequest;
import vn.aicf.mobile.web.dto.UserDtos.UpdateProfileRequest;
import vn.aicf.mobile.web.dto.UserDtos.UserResponse;

import java.util.List;
import java.util.Locale;

/**
 * Hồ sơ cá nhân (mọi người dùng) và quản lý tài khoản của quán.
 *
 * <p>Luật phân quyền quản lý tài khoản (ai vào được API do quyền USER_MANAGE quyết định, xem SecurityConfig):
 * <ul>
 *   <li>Chủ quán (ADMIN): tạo / sửa / khóa mọi tài khoản, gán mọi vai trò.</li>
 *   <li>Người khác có quyền USER_MANAGE (mặc định quản lý): chỉ tạo / sửa / khóa tài khoản NHÂN VIÊN
 *       (thu ngân, pha chế, phục vụ, giao hàng) - không tự "phong" ai lên quản lý / chủ quán.</li>
 *   <li>Không ai tự hạ quyền hoặc tự khóa chính mình (tránh quán mất người quản trị).</li>
 * </ul>
 * Mật khẩu băm BCrypt; với 1 kết nối SQLite, băm ngay trong giao dịch chỉ khi tạo / đổi (thao tác hiếm).
 */
@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final PermissionService permissions;

    public UserService(UserRepository users, PasswordEncoder encoder, PermissionService permissions) {
        this.users = users;
        this.encoder = encoder;
        this.permissions = permissions;
    }

    /** Đổi Entity sang DTO, kèm danh sách quyền theo vai trò. */
    private UserResponse view(User u) {
        return UserResponse.of(u, permissions.of(u.getRole()));
    }

    @Transactional(readOnly = true)
    public UserResponse me(AuthUser me) {
        return view(get(me.id()));
    }

    @Transactional
    public UserResponse updateProfile(AuthUser me, UpdateProfileRequest r) {
        User u = get(me.id());
        String email = normalizeEmail(r.email());
        if (email != null && !email.equalsIgnoreCase(u.getEmail()) && users.existsByEmail(email)) {
            throw ApiException.conflict("Email đã được dùng cho tài khoản khác");
        }
        u.setFullName(r.fullName().trim());
        u.setEmail(email);
        u.setPhone(AuthService.blankToNull(r.phone()));
        return view(u);   // trong giao dịch: JPA tự UPDATE khi kết thúc (dirty checking), không cần save()
    }

    /** Đổi mật khẩu. Tài khoản Google chưa có mật khẩu thì được đặt mật khẩu mới không cần mật khẩu cũ. */
    @Transactional
    public void changePassword(AuthUser me, ChangePasswordRequest r) {
        User u = get(me.id());
        if (u.getPasswordHash() != null
                && (r.currentPassword() == null || !encoder.matches(r.currentPassword(), u.getPasswordHash()))) {
            throw ApiException.badRequest("Mật khẩu hiện tại không đúng");
        }
        u.setPasswordHash(encoder.encode(r.newPassword()));
    }

    // ---------------- Chủ quán / quản lý ----------------

    /** Danh sách tài khoản: chủ quán trước, rồi quản lý, thu ngân, pha chế... (thứ tự khai báo trong enum Role). */
    @Transactional(readOnly = true)
    public List<UserResponse> list() {
        return users.findAll(Sort.by("username")).stream()
                .sorted((a, b) -> a.getRole().compareTo(b.getRole()))
                .map(this::view).toList();
    }

    @Transactional
    public UserResponse create(AuthUser me, CreateUserRequest r) {
        requireCanAssign(me, r.role());
        String username = r.username().trim().toLowerCase(Locale.ROOT);
        String email = normalizeEmail(r.email());
        if (users.existsByUsername(username)) {
            throw ApiException.conflict("Tên đăng nhập \"" + username + "\" đã có người dùng");
        }
        if (email != null && users.existsByEmail(email)) {
            throw ApiException.conflict("Email đã được dùng cho tài khoản khác");
        }
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(r.password()));
        u.setFullName(r.fullName().trim());
        u.setEmail(email);
        u.setPhone(AuthService.blankToNull(r.phone()));
        u.setRole(r.role());
        return view(users.save(u));
    }

    @Transactional
    public UserResponse adminUpdate(AuthUser me, Long id, AdminUpdateRequest r) {
        User u = get(id);
        if (u.getId().equals(me.id()) && (r.role() != u.getRole() || !r.active())) {
            throw ApiException.badRequest("Không thể tự đổi vai trò hoặc tự khóa tài khoản của chính mình");
        }
        if (!u.getId().equals(me.id())) {
            requireCanAssign(me, u.getRole());   // được đụng vào tài khoản này không
            requireCanAssign(me, r.role());      // được gán vai trò mới không
        }
        u.setFullName(r.fullName().trim());
        u.setPhone(AuthService.blankToNull(r.phone()));
        u.setRole(r.role());
        u.setActive(r.active());
        if (r.newPassword() != null && !r.newPassword().isBlank()) {
            if (r.newPassword().length() < 6) {
                throw ApiException.badRequest("Mật khẩu mới dài ít nhất 6 ký tự");
            }
            u.setPasswordHash(encoder.encode(r.newPassword()));
        }
        return view(u);
    }

    /** Quản lý chỉ làm việc với tài khoản nhân viên (Role.isStaff); chủ quán thì không giới hạn. */
    private static void requireCanAssign(AuthUser me, Role role) {
        if (!me.isAdmin() && !role.isStaff()) {
            throw ApiException.forbidden("Chỉ chủ quán được quản lý tài khoản " + role.label().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * Email lưu CHỮ THƯỜNG: đăng nhập / đăng ký Firebase tìm tài khoản theo email chữ thường (AuthService),
     * còn so sánh "=" và UNIQUE của SQLite phân biệt hoa thường. Lưu "Lan@Gmail.com" thì người đó không đăng nhập
     * được bằng Firebase, và bấm Đăng ký sẽ sinh thêm 1 tài khoản Nhân viên trùng email.
     */
    private static String normalizeEmail(String email) {
        String e = AuthService.blankToNull(email);
        return e == null ? null : e.toLowerCase(Locale.ROOT);
    }

    private User get(Long id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy người dùng #" + id));
    }
}
