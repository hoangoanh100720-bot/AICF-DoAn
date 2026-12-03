package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.StockMovement;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/** Truy vấn bảng STOCK_MOVEMENTS (lịch sử kho). */
public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    /** Các món (order_items) trong danh sách này đã bị trừ kho chưa -> trả id các món ĐÃ trừ. */
    @Query("SELECT DISTINCT m.orderItemId FROM StockMovement m WHERE m.reason = vn.aicf.mobile.domain.StockMovement.Reason.SALE"
            + " AND m.orderItemId IN :itemIds")
    List<Long> deductedItemIds(@Param("itemIds") Collection<Long> itemIds);

    /** Số dòng lịch sử kho của 1 nguyên liệu (> 0 thì không cho xóa nguyên liệu). */
    long countByIngredientId(Long ingredientId);

    /** Lịch sử mới nhất trước (tất cả hoặc 1 nguyên liệu). */
    @Query("SELECT m FROM StockMovement m JOIN FETCH m.ingredient LEFT JOIN FETCH m.createdBy"
            + " WHERE (:ingredientId IS NULL OR m.ingredient.id = :ingredientId) ORDER BY m.id DESC")
    List<StockMovement> latest(@Param("ingredientId") Long ingredientId, Pageable page);

    /** Lượng đã dùng để pha món từ thời điểm from: [ingredientId, tổng lượng dùng (số dương)]. */
    @Query("SELECT m.ingredient.id, -SUM(m.changeQty) FROM StockMovement m"
            + " WHERE m.reason = vn.aicf.mobile.domain.StockMovement.Reason.SALE AND m.createdAt >= :from"
            + " GROUP BY m.ingredient.id")
    List<Object[]> usageSince(@Param("from") LocalDateTime from);
}
