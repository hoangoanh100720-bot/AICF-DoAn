package vn.aicf.mobile.domain;

/**
 * Trạng thái của TỪNG MÓN trong bill (suy ra từ 2 cột order_items.made_at / served_at, không lưu riêng).
 *
 * <pre>
 *   PENDING ──(quầy bấm Xong)──> READY ──(bấm Đã mang ra)──> SERVED
 * </pre>
 * Khác {@link OrderStatus} (trạng thái cả bill): bill "Chờ pha" vì khách vừa gọi thêm 1 trà vẫn có
 * 2 cà phê ở SERVED. Màn pha chế chỉ hiện món PENDING; chỉ bớt được món PENDING.
 */
public enum ItemStage {
    PENDING("Chờ pha"),
    READY("Xong · chờ mang ra"),
    SERVED("Đã mang ra");

    private final String label;

    ItemStage(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
