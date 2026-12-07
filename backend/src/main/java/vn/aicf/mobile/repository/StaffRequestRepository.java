package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.aicf.mobile.domain.StaffRequest;

import java.time.LocalDateTime;
import java.util.List;

public interface StaffRequestRepository extends JpaRepository<StaffRequest, Long> {

    List<StaffRequest> findByUserIdOrderByIdDesc(Long userId);

    List<StaffRequest> findByStatusOrderByIdAsc(StaffRequest.Status status);

    long countByStatus(StaffRequest.Status status);

    @Query("""
            SELECT COALESCE(SUM(r.amount), 0) FROM StaffRequest r
            WHERE r.user.id = :userId AND r.type = vn.aicf.mobile.domain.StaffRequest.Type.ADVANCE
              AND r.status = vn.aicf.mobile.domain.StaffRequest.Status.APPROVED
              AND r.decidedAt >= :from AND r.decidedAt < :to
            """)
    long approvedAdvances(@Param("userId") Long userId, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
