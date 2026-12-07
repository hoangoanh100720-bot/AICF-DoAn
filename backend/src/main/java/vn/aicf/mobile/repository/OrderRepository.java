package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.CustomerOrder;
import vn.aicf.mobile.domain.OrderStatus;
import vn.aicf.mobile.domain.PaymentMethod;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<CustomerOrder, Long> {

    List<CustomerOrder> findByStatusInOrderByIdAsc(Collection<OrderStatus> statuses);

    boolean existsByTableIdAndStatusIn(Long tableId, Collection<OrderStatus> statuses);

    Optional<CustomerOrder> findByRequestId(String requestId);

    List<CustomerOrder> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByIdDesc(LocalDateTime from, LocalDateTime to);

    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(LocalDateTime from, LocalDateTime to);

    long countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(OrderStatus status, LocalDateTime from, LocalDateTime to);

    @Query("""
            SELECT COALESCE(SUM(o.totalAmount), 0) FROM CustomerOrder o
            WHERE o.paid = true AND o.status <> vn.aicf.mobile.domain.OrderStatus.CANCELLED
              AND o.paidAt >= :from AND o.paidAt < :to
            """)
    long revenueBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            SELECT COALESCE(SUM(o.totalAmount), 0) FROM CustomerOrder o
            WHERE o.paid = true AND o.status <> vn.aicf.mobile.domain.OrderStatus.CANCELLED
              AND o.paymentMethod = :method AND o.paidAt >= :from AND o.paidAt < :to
            """)
    long revenueByMethod(@Param("method") PaymentMethod method, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            SELECT COUNT(o) FROM CustomerOrder o
            WHERE o.paid = true AND o.status <> vn.aicf.mobile.domain.OrderStatus.CANCELLED
              AND o.paidAt >= :from AND o.paidAt < :to
            """)
    long paidCountBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
