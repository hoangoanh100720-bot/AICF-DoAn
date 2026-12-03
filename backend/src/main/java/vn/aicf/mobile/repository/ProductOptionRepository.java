package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.ProductOption;

import java.util.Collection;
import java.util.List;

/** Truy vấn bảng PRODUCT_OPTIONS (size, topping). */
public interface ProductOptionRepository extends JpaRepository<ProductOption, Long> {

    /** Mọi tùy chọn kèm danh mục + nguyên liệu (1 câu truy vấn), xếp theo nhóm rồi thứ tự trong nhóm. */
    @Query("SELECT o FROM ProductOption o LEFT JOIN FETCH o.category LEFT JOIN FETCH o.ingredient"
            + " ORDER BY o.groupName, o.sortOrder, o.id")
    List<ProductOption> findAllWithRefs();

    /** Các tùy chọn theo id, kèm danh mục + nguyên liệu. */
    @Query("SELECT o FROM ProductOption o LEFT JOIN FETCH o.category LEFT JOIN FETCH o.ingredient WHERE o.id IN :ids")
    List<ProductOption> findWithRefs(@Param("ids") Collection<Long> ids);

    /** Trùng tên trong cùng nhóm + cùng phạm vi áp dụng (cùng danh mục, hoặc cùng "mọi món"). */
    @Query("SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END FROM ProductOption o LEFT JOIN o.category c"
            + " WHERE LOWER(o.groupName) = LOWER(:group) AND LOWER(o.name) = LOWER(:name)"
            + " AND ((:categoryId IS NULL AND c.id IS NULL) OR c.id = :categoryId)"
            + " AND (:exceptId IS NULL OR o.id <> :exceptId)")
    boolean existsSame(@Param("group") String group, @Param("name") String name,
                       @Param("categoryId") Long categoryId, @Param("exceptId") Long exceptId);

    /** Số món trong đơn đã chọn tùy chọn này (> 0 thì không xóa, chỉ ngừng bán). */
    @Query(value = "SELECT COUNT(*) FROM order_item_options WHERE option_id = :id", nativeQuery = true)
    long countOrderUses(@Param("id") Long id);

    /** Số tùy chọn đang trừ kho nguyên liệu này (> 0 thì không xóa nguyên liệu). */
    long countByIngredientId(Long ingredientId);
}
