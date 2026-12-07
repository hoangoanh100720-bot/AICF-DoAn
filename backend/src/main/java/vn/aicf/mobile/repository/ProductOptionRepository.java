package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.ProductOption;

import java.util.Collection;
import java.util.List;

public interface ProductOptionRepository extends JpaRepository<ProductOption, Long> {

    @Query("SELECT o FROM ProductOption o LEFT JOIN FETCH o.category LEFT JOIN FETCH o.ingredient"
            + " ORDER BY o.groupName, o.sortOrder, o.id")
    List<ProductOption> findAllWithRefs();

    @Query("SELECT o FROM ProductOption o LEFT JOIN FETCH o.category LEFT JOIN FETCH o.ingredient WHERE o.id IN :ids")
    List<ProductOption> findWithRefs(@Param("ids") Collection<Long> ids);

    @Query("SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END FROM ProductOption o LEFT JOIN o.category c"
            + " WHERE LOWER(o.groupName) = LOWER(:group) AND LOWER(o.name) = LOWER(:name)"
            + " AND ((:categoryId IS NULL AND c.id IS NULL) OR c.id = :categoryId)"
            + " AND (:exceptId IS NULL OR o.id <> :exceptId)")
    boolean existsSame(@Param("group") String group, @Param("name") String name,
                       @Param("categoryId") Long categoryId, @Param("exceptId") Long exceptId);

    @Query(value = "SELECT COUNT(*) FROM order_item_options WHERE option_id = :id", nativeQuery = true)
    long countOrderUses(@Param("id") Long id);

    long countByIngredientId(Long ingredientId);
}
