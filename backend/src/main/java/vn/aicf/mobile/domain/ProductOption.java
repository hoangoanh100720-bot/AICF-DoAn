package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

/**
 * Bảng PRODUCT_OPTIONS - tùy chọn món có giá: Size M / L, topping trân châu... (tạo ở db/migration/V3).
 * Giá tùy chọn cộng vào giá món; tùy chọn có thể trừ kho 1 nguyên liệu khi quầy bấm Xong.
 */
@Getter
@Setter
@Entity
@Table(name = "product_options")
public class ProductOption extends BaseEntity {

    /** Nhóm: "Size", "Topping"... Các tùy chọn cùng tên nhóm hiện chung 1 khối khi gọi món. */
    @Column(name = "group_name", nullable = false)
    private String groupName;

    @Column(nullable = false)
    private String name;

    /** Giá cộng thêm cho 1 phần (đồng). */
    @Column(nullable = false)
    private long price;

    /** true = trong nhóm chỉ chọn 1 (Size); false = chọn nhiều (Topping). */
    @Column(name = "single_choice", nullable = false)
    private boolean singleChoice;

    /** Áp cho món thuộc danh mục này; null = áp cho mọi món. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** Nguyên liệu trừ kho khi pha xong (null = không trừ kho). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ingredient_id")
    private Ingredient ingredient;

    /** Lượng nguyên liệu cho 1 phần (vd 30 g trân châu). */
    @Column(name = "ingredient_qty")
    private Double ingredientQty;

    /** false = ngừng bán: không hiện khi gọi món, bill cũ vẫn giữ. */
    @Column(nullable = false)
    private boolean available = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** Áp được cho món thuộc danh mục categoryId không. */
    public boolean appliesTo(Long categoryId) {
        return category == null || category.getId().equals(categoryId);
    }

    /**
     * Đang hết: chủ quán tắt "Đang bán", hoặc nguyên liệu trong kho không đủ 1 phần
     * (vd trân châu còn 20 g mà 1 phần cần 30 g) -> app hiện "Hết", máy chủ không nhận.
     */
    public boolean isSoldOut() {
        return !available || (ingredient != null && ingredientQty != null && ingredient.getStock() < ingredientQty);
    }
}
