package vn.aicf.mobile.domain;

import java.util.EnumSet;
import java.util.Set;

import static vn.aicf.mobile.domain.Role.BARISTA;
import static vn.aicf.mobile.domain.Role.CASHIER;
import static vn.aicf.mobile.domain.Role.DELIVERY;
import static vn.aicf.mobile.domain.Role.MANAGER;
import static vn.aicf.mobile.domain.Role.WAITER;

/**
 * DANH SÁCH QUYỀN (permission) - mỗi quyền là 1 ô tick trên màn Phân quyền.
 *
 * <p>Cách hoạt động (giống AICF, rút gọn):
 * <ol>
 *   <li>Bảng role_permissions lưu "vai trò X có quyền Y" (1 dòng / 1 ô được tick).</li>
 *   <li>Mỗi request, JwtAuthFilter nạp quyền theo vai trò của người gọi và gắn dạng "PERM_PAYMENT", "PERM_STATS_VIEW"...</li>
 *   <li>Controller chặn bằng {@code @PreAuthorize("hasAuthority('PERM_PAYMENT')")} hoặc SecurityConfig chặn theo đường dẫn;
 *       Service kiểm tra luật chi tiết bằng {@code me.can(Perm.ORDER_CANCEL)}.</li>
 *   <li>App nhận danh sách quyền trong /api/users/me để ẩn / hiện màn hình (app.js).</li>
 * </ol>
 * Chủ quán (ADMIN) luôn có MỌI quyền, không lưu trong bảng. {@link #defaults} là quyền mặc định của
 * 5 vai trò còn lại: lần đầu chạy (bảng trống) và khi bấm "Khôi phục mặc định" thì ghi lại đúng các quyền này.
 */
public enum Perm {
    // ---------- Bán hàng ----------
    ORDER("Bán hàng", "Gọi món, mở bill, xem đơn", CASHIER, WAITER, MANAGER, BARISTA, DELIVERY),
    KITCHEN("Bán hàng", "Pha chế: bắt đầu làm, báo xong", CASHIER, BARISTA, MANAGER),
    PAYMENT("Bán hàng", "Thu tiền (tiền mặt, chuyển khoản)", CASHIER, WAITER, MANAGER),
    ORDER_CANCEL("Bán hàng", "Hủy bill đã pha, bất kỳ lúc nào chưa thu tiền", MANAGER),

    // ---------- Ca làm & két ----------
    SHIFT_OPEN("Ca & két", "Mở / đóng ca, ghi thu chi két", CASHIER, MANAGER),
    SHIFT_MANAGE("Ca & két", "Xem mọi ca, chênh lệch két", MANAGER),

    // ---------- Nhân sự ----------
    ATTENDANCE("Nhân sự", "Chấm công, xin nghỉ / tạm ứng của bản thân", CASHIER, BARISTA, WAITER, DELIVERY, MANAGER),
    HR_MANAGE("Nhân sự", "Bảng công, lương giờ, xếp lịch ca, duyệt đơn", MANAGER),
    USER_MANAGE("Nhân sự", "Tạo / khóa tài khoản nhân viên", MANAGER),

    // ---------- Quản lý quán ----------
    MENU_MANAGE("Quản lý", "Sửa thực đơn, bàn, size / topping", MANAGER),
    INVENTORY_MANAGE("Quản lý", "Kho nguyên liệu, công thức món", MANAGER),
    STATS_VIEW("Quản lý", "Xem thống kê, báo cáo; AI trả lời số liệu kinh doanh", MANAGER),
    SETTINGS("Quản lý", "Cài đặt quán, tài khoản ngân hàng, SePay, AI"),

    // ---------- Trợ lý AI ----------
    AI_CHAT("Trợ lý AI", "Hỏi trợ lý AI", CASHIER, BARISTA, WAITER, DELIVERY, MANAGER);

    private final String group;
    private final String label;
    private final Set<Role> defaults;

    Perm(String group, String label, Role... defaults) {
        this.group = group;
        this.label = label;
        this.defaults = defaults.length == 0 ? EnumSet.noneOf(Role.class) : EnumSet.of(defaults[0], defaults);
    }

    /** Nhóm hiển thị trên màn Phân quyền ("Bán hàng", "Ca & két"...). */
    public String group() {
        return group;
    }

    /** Mô tả tiếng Việt của ô tick. */
    public String label() {
        return label;
    }

    /** Các vai trò (ngoài chủ quán) có quyền này theo mặc định. */
    public Set<Role> defaults() {
        return defaults;
    }

    /** Tên quyền dùng trong Spring Security: PERM_PAYMENT... */
    public String authority() {
        return "PERM_" + name();
    }
}
