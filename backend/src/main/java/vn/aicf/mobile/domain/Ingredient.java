package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

/**
 * Bảng INGREDIENTS - nguyên liệu trong kho.
 * Tồn kho ({@link #stock}) chỉ đổi qua nghiệp vụ kho (pha xong món, nhập hàng, kiểm kho) để luôn có lịch sử
 * trong bảng stock_movements - API sửa nguyên liệu (PUT) không sửa tồn kho.
 */
@Getter
@Setter
@Entity
@Table(name = "ingredients")
public class Ingredient extends BaseEntity {

    @Column(nullable = false, unique = true)
    private String name;

    /** Đơn vị: g, ml, quả, cái... */
    @Column(nullable = false)
    private String unit;

    /** Tồn kho hiện tại (có thể âm nếu bán nhiều hơn số đã nhập -> cần kiểm kho). */
    @Column(nullable = false)
    private double stock;

    /** Ngưỡng báo "sắp hết". */
    @Column(name = "min_stock", nullable = false)
    private double minStock;

    /** Đang ở mức sắp hết / hết. */
    public boolean isLow() {
        return stock <= minStock;
    }
}
