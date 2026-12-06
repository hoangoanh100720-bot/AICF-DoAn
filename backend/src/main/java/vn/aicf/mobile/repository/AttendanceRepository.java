package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.Attendance;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Truy vấn bảng ATTENDANCE (chấm công).                                                   [Khối 10 - TV4] */
public interface AttendanceRepository extends JpaRepository<Attendance, Long> {

    /** Lần chấm công của 1 người trong 1 ngày (tối đa 1, CSDL có UNIQUE). */
    Optional<Attendance> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    /** Mọi lần chấm công trong [from, to] - bảng công tháng, báo cáo hôm nay. */
    List<Attendance> findByWorkDateBetweenOrderByWorkDateAscIdAsc(LocalDate from, LocalDate to);

    /** Chấm công của 1 người trong [from, to] - chi tiết từng ngày của bảng công. */
    List<Attendance> findByUserIdAndWorkDateBetweenOrderByWorkDateAsc(Long userId, LocalDate from, LocalDate to);
}
