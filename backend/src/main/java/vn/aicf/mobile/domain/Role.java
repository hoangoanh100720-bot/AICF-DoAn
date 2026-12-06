package vn.aicf.mobile.domain;

/**
 * 6 VAI TRÒ trong quán (cột users.role), giống app nhân viên AICF. App chỉ dùng NỘI BỘ quán, không có tài khoản khách.
 * <pre>
 *   Vai trò    Tên hiển thị   Việc chính (quyền MẶC ĐỊNH, chủ quán tick lại được ở màn Phân quyền)
 *   ADMIN      Chủ quán       Toàn quyền, luôn có mọi quyền (không bỏ tick được, tránh quán bị "khóa ngoài")
 *   MANAGER    Quản lý        Thực đơn, kho, thống kê, tài khoản nhân viên, xem mọi ca két, xếp lịch, duyệt đơn
 *   CASHIER    Thu ngân       Gọi món, pha chế, thu tiền, mở / đóng ca két
 *   BARISTA    Pha chế        Màn pha chế (nhận món, báo xong), chấm công
 *   WAITER     Phục vụ        Sơ đồ bàn, gọi món, mang ra, thu tiền tại bàn
 *   DELIVERY   Giao hàng      Xem đơn mang đi, chấm công
 * </pre>
 * Vai trò chỉ là "nhóm người"; việc ai ĐƯỢC LÀM GÌ do bảng role_permissions quyết định
 * (xem {@link Perm} và PermissionService). Spring Security nhận cả "ROLE_ADMIN" lẫn "PERM_PAYMENT"... (JwtAuthFilter).
 * Thứ tự khai báo = thứ tự hiện trong danh sách nhân viên (chủ quán trước).
 */
public enum Role {
    ADMIN("Chủ quán"),
    MANAGER("Quản lý"),
    CASHIER("Thu ngân"),
    BARISTA("Pha chế"),
    WAITER("Phục vụ"),
    DELIVERY("Giao hàng");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    /** Tên tiếng Việt để hiển thị. */
    public String label() {
        return label;
    }

    /**
     * Vai trò "nhân viên" (không phải chủ quán / quản lý). Quản lý chỉ được tạo, sửa, khóa
     * tài khoản thuộc các vai trò này (UserService.requireCanAssign).
     */
    public boolean isStaff() {
        return this != ADMIN && this != MANAGER;
    }
}
