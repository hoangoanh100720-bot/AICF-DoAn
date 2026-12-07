package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.OrderItem;

import java.time.LocalDateTime;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    record TopProduct(String productName, long quantity, long revenue) {
    }

    @Query("""
            SELECT new vn.aicf.mobile.repository.OrderItemRepository$TopProduct(
                     i.productName, SUM(i.quantity), SUM((i.unitPrice + i.optionsPrice) * i.quantity))
            FROM OrderItem i JOIN i.order o
            WHERE o.paid = true AND o.status <> vn.aicf.mobile.domain.OrderStatus.CANCELLED
              AND o.paidAt >= :from AND o.paidAt < :to
            GROUP BY i.productName
            ORDER BY SUM(i.quantity) DESC
            """)
    List<TopProduct> topProducts(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable page);

    @Query("""
            SELECT i.product.id FROM OrderItem i JOIN i.order o
            WHERE o.paid = true AND o.status <> vn.aicf.mobile.domain.OrderStatus.CANCELLED
              AND i.product IS NOT NULL AND o.paidAt >= :from
            GROUP BY i.product.id
            ORDER BY SUM(i.quantity) DESC
            """)
    List<Long> bestSellerIds(@Param("from") LocalDateTime from, Pageable page);
}
