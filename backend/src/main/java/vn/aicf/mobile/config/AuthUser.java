package vn.aicf.mobile.config;

import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;

import java.util.Set;

/**
 * Người dùng ĐANG ĐĂNG NHẬP của request hiện tại (do {@link JwtAuthFilter} tạo từ token).
 * Controller nhận bằng {@code @AuthenticationPrincipal AuthUser me}.
 * Là record bất biến, chỉ chứa thông tin cần thiết - không giữ Entity để tránh lỗi lazy-loading ngoài giao dịch.
 *
 * @param perms quyền của vai trò lúc gửi request (đọc từ PermissionService, chủ quán = mọi quyền)
 */
public record AuthUser(Long id, String username, String fullName, Role role, Set<Perm> perms) {

    public static AuthUser of(User u, Set<Perm> perms) {
        return new AuthUser(u.getId(), u.getUsername(), u.getFullName(), u.getRole(), perms);
    }

    /** Có quyền này không. Service dùng cho luật chi tiết, vd {@code me.can(Perm.ORDER_CANCEL)}. */
    public boolean can(Perm perm) {
        return perms.contains(perm);
    }

    /** Chủ quán. */
    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /**
     * Được xem SỐ LIỆU KINH DOANH (quyền STATS_VIEW; mặc định chủ quán + quản lý).
     * Trợ lý AI dùng để quyết định có trả lời doanh thu / ca két / chấm công hay không.
     */
    public boolean isManager() {
        return can(Perm.STATS_VIEW);
    }
}
