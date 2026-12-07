package vn.aicf.mobile.domain;

import java.util.EnumSet;
import java.util.Set;

import static vn.aicf.mobile.domain.Role.BARISTA;
import static vn.aicf.mobile.domain.Role.CASHIER;
import static vn.aicf.mobile.domain.Role.DELIVERY;
import static vn.aicf.mobile.domain.Role.MANAGER;
import static vn.aicf.mobile.domain.Role.WAITER;

public enum Perm {
    ORDER("Bán hàng", "Gọi món, mở bill, xem đơn", CASHIER, WAITER, MANAGER, BARISTA, DELIVERY),
    KITCHEN("Bán hàng", "Pha chế: bắt đầu làm, báo xong", CASHIER, BARISTA, MANAGER),
    PAYMENT("Bán hàng", "Thu tiền (tiền mặt, chuyển khoản)", CASHIER, WAITER, MANAGER),
    ORDER_CANCEL("Bán hàng", "Hủy bill đã pha, bất kỳ lúc nào chưa thu tiền", MANAGER),

    SHIFT_OPEN("Ca & két", "Mở / đóng ca, ghi thu chi két", CASHIER, MANAGER),
    SHIFT_MANAGE("Ca & két", "Xem mọi ca, chênh lệch két", MANAGER),

    ATTENDANCE("Nhân sự", "Chấm công, xin nghỉ / tạm ứng của bản thân", CASHIER, BARISTA, WAITER, DELIVERY, MANAGER),
    HR_MANAGE("Nhân sự", "Bảng công, lương giờ, xếp lịch ca, duyệt đơn", MANAGER),
    USER_MANAGE("Nhân sự", "Tạo / khóa tài khoản nhân viên", MANAGER),

    MENU_MANAGE("Quản lý", "Sửa thực đơn, bàn, size / topping", MANAGER),
    INVENTORY_MANAGE("Quản lý", "Kho nguyên liệu, công thức món", MANAGER),
    STATS_VIEW("Quản lý", "Xem thống kê, báo cáo; AI trả lời số liệu kinh doanh", MANAGER),
    SETTINGS("Quản lý", "Cài đặt quán, tài khoản ngân hàng, SePay, AI"),

    AI_CHAT("Trợ lý AI", "Hỏi trợ lý AI", CASHIER, BARISTA, WAITER, DELIVERY, MANAGER);

    private final String group;
    private final String label;
    private final Set<Role> defaults;

    Perm(String group, String label, Role... defaults) {
        this.group = group;
        this.label = label;
        this.defaults = defaults.length == 0 ? EnumSet.noneOf(Role.class) : EnumSet.of(defaults[0], defaults);
    }

    public String group() {
        return group;
    }

    public String label() {
        return label;
    }

    public Set<Role> defaults() {
        return defaults;
    }

    public String authority() {
        return "PERM_" + name();
    }
}
