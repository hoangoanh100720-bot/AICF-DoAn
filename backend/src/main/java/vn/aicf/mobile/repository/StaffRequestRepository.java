package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.StaffRequest;

import java.time.LocalDateTime;
import java.util.List;

/** Truy vấn bảng STAFF_REQUESTS (đơn xin nghỉ / tạm ứng).                                  [Khối 10 - TV4] */
public interface StaffRequestRepository extends JpaRepository<StaffRequest, Long> {

    /** Đơn của 1 người, mới nhất trước. */
    List<StaffRequest> findByUserIdOrderByIdDesc(Long userId);

    /** Đơn theo trạng thái (hộp duyệt của quản lý), cũ nhất trước: đơn gửi trước duyệt trước. */
    List<StaffRequest> findByStatusOrderByIdAsc(StaffRequest.Status status);

    long countByStatus(StaffRequest.Status status);

    /** Tổng tạm ứng ĐÃ DUYỆT của 1 người, duyệt trong [from, to) - trừ vào lương tháng. */
    @Query("""
            SELECT COALESCE(SUM(r.amount), 0) FROM StaffRequest r
            WHERE r.user.id = :userId AND r.type = vn.aicf.mobile.domain.StaffRequest.Type.ADVANCE
              AND r.status = vn.aicf.mobile.domain.StaffRequest.Status.APPROVED
              AND r.decidedAt >= :from AND r.decidedAt < :to
            """)
    long approvedAdvances(@Param("userId") Long userId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
