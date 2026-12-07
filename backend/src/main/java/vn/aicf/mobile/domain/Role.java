package vn.aicf.mobile.domain;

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

    public String label() {
        return label;
    }

    public boolean isStaff() {
        return this != ADMIN && this != MANAGER;
    }
}
