package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.RecipeItem;

import java.util.Collection;
import java.util.List;

/** Truy vấn bảng RECIPE_ITEMS (công thức món). */
public interface RecipeItemRepository extends JpaRepository<RecipeItem, Long> {

    /** Công thức của các món, nạp sẵn nguyên liệu (JOIN FETCH) để không truy vấn lặp từng dòng. */
    @Query("SELECT r FROM RecipeItem r JOIN FETCH r.ingredient WHERE r.product.id IN :productIds")
    List<RecipeItem> findWithIngredient(@Param("productIds") Collection<Long> productIds);

    /** Số món đang dùng nguyên liệu này (chặn xóa nguyên liệu còn trong công thức). */
    long countByIngredientId(Long ingredientId);

    /** Số dòng công thức mỗi nguyên liệu: [ingredientId, số món]. */
    @Query("SELECT r.ingredient.id, COUNT(r) FROM RecipeItem r GROUP BY r.ingredient.id")
    List<Object[]> countByIngredient();

    @Modifying
    @Query("DELETE FROM RecipeItem r WHERE r.product.id = :productId")
    void deleteByProduct(@Param("productId") Long productId);
}
