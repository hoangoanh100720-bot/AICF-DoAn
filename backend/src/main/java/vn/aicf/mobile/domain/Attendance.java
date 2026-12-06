package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Bảng ATTENDANCE - 1 lần chấm công (vào ca, nghỉ giữa ca, ra ca) của 1 người trong 1 ngày.  [Khối 10 - TV4] */
@Getter
@Setter
@Entity
@Table(name = "attendance")
public class Attendance extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "check_in", nullable = false)
    private LocalDateTime checkIn;

    @Column(name = "check_out")
    private LocalDateTime checkOut;

    /** Đang nghỉ giữa ca từ lúc này; null = không nghỉ. */
    @Column(name = "break_start")
    private LocalDateTime breakStart;

    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes;

    @Column(name = "late_minutes", nullable = false)
    private int lateMinutes;

    @Column(name = "early_minutes", nullable = false)
    private int earlyMinutes;

    @Column(name = "worked_minutes")
    private Integer workedMinutes;
}
