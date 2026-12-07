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

@Getter
@Setter
@Entity
@Table(name = "product_options")
public class ProductOption extends BaseEntity {

    @Column(name = "group_name", nullable = false)
    private String groupName;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private long price;

    @Column(name = "single_choice", nullable = false)
    private boolean singleChoice;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ingredient_id")
    private Ingredient ingredient;

    @Column(name = "ingredient_qty")
    private Double ingredientQty;

    @Column(nullable = false)
    private boolean available = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    public boolean appliesTo(Long categoryId) {
        return category == null || category.getId().equals(categoryId);
    }

    public boolean isSoldOut() {
        return !available || (ingredient != null && ingredientQty != null && ingredient.getStock() < ingredientQty);
    }
}
