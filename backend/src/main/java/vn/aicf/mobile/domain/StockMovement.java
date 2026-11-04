package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

/** Bảng STOCK_MOVEMENTS - 1 lần tồn kho thay đổi (xuất khi pha món, nhập hàng, kiểm kho). */
@Getter
@Setter
@Entity
@Table(name = "stock_movements")
public class StockMovement extends BaseEntity {

    /** Lý do thay đổi tồn kho. */
    public enum Reason {
        SALE("Pha món"), IMPORT("Nhập hàng"), ADJUST("Kiểm kho");

        private final String label;

        Reason(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id", nullable = false)
    private Ingredient ingredient;

    /** Âm = xuất, dương = nhập. */
    @Column(name = "change_qty", nullable = false)
    private double changeQty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Reason reason;

    /** Món đã pha (với SALE) - dùng để mỗi món chỉ bị trừ kho 1 lần. */
    @Column(name = "order_item_id")
    private Long orderItemId;

    @Column(name = "order_code")
    private String orderCode;

    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Column(name = "stock_after", nullable = false)
    private double stockAfter;
}
