package vn.aicf.mobile.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.Shift;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Truy vấn bảng SHIFTS (ca làm & két).                                                   [Khối 9 - TV2] */
public interface ShiftRepository extends JpaRepository<Shift, Long> {

    /** Ca đang mở (tối đa 1, CSDL có chỉ mục UNIQUE bảo đảm). */
    Optional<Shift> findFirstByStatus(Shift.Status status);

    /** Lịch sử ca, mới nhất trước. */
    List<Shift> findByOrderByIdDesc(Pageable page);

    /** Các ca đã đóng trong khoảng [from, to) - báo cáo vận hành trong ngày. */
    List<Shift> findByClosedAtGreaterThanEqualAndClosedAtLessThan(LocalDateTime from, LocalDateTime to);
}
