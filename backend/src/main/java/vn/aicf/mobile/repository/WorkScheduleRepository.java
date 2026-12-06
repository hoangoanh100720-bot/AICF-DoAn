package vn.aicf.mobile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import vn.aicf.mobile.domain.WorkSchedule;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Truy vấn bảng WORK_SCHEDULES (lịch ca).                                                 [Khối 10 - TV4] */
public interface WorkScheduleRepository extends JpaRepository<WorkSchedule, Long> {

    Optional<WorkSchedule> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    /** Lịch trong [from, to], theo ngày rồi theo giờ bắt đầu. */
    List<WorkSchedule> findByWorkDateBetweenOrderByWorkDateAscStartTimeAsc(LocalDate from, LocalDate to);
}
