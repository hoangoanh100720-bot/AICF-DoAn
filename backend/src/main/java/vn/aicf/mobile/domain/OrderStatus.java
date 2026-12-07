package vn.aicf.mobile.domain;

import java.util.Map;
import java.util.Set;

public enum OrderStatus {
    NEW("Chờ pha"),
    PREPARING("Đang pha"),
    READY("Đã xong, chờ mang ra"),
    SERVED("Đã phục vụ"),
    COMPLETED("Hoàn tất"),
    CANCELLED("Đã hủy");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    private static final Map<OrderStatus, Set<OrderStatus>> NEXT = Map.of(
            NEW, Set.of(PREPARING, READY, CANCELLED),
            PREPARING, Set.of(READY, CANCELLED),
            READY, Set.of(SERVED, CANCELLED),
            SERVED, Set.of(CANCELLED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of());

    public boolean canMoveTo(OrderStatus target) {
        return NEXT.get(this).contains(target);
    }

    public boolean isFinal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
