package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.StockMovement;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    @Query("SELECT DISTINCT m.orderItemId FROM StockMovement m WHERE m.reason = vn.aicf.mobile.domain.StockMovement.Reason.SALE"
            + " AND m.orderItemId IN :itemIds")
    List<Long> deductedItemIds(@Param("itemIds") Collection<Long> itemIds);

    long countByIngredientId(Long ingredientId);

    @Query("SELECT m FROM StockMovement m JOIN FETCH m.ingredient LEFT JOIN FETCH m.createdBy"
            + " WHERE (:ingredientId IS NULL OR m.ingredient.id = :ingredientId) ORDER BY m.id DESC")
    List<StockMovement> latest(@Param("ingredientId") Long ingredientId, Pageable page);

    @Query("SELECT m.ingredient.id, -SUM(m.changeQty) FROM StockMovement m"
            + " WHERE m.reason = vn.aicf.mobile.domain.StockMovement.Reason.SALE AND m.createdAt >= :from"
            + " GROUP BY m.ingredient.id")
    List<Object[]> usageSince(@Param("from") LocalDateTime from);
}
