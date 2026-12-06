package vn.aicf.mobile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import vn.aicf.mobile.common.BaseEntity;

import java.time.LocalDateTime;

/** Bảng SHIFTS - 1 ca làm gắn với két tiền mặt (mở ca -> bán -> đóng ca đếm tiền).        [Khối 9 - TV2] */
@Getter
@Setter
@Entity
@Table(name = "shifts")
public class Shift extends BaseEntity {

    public enum Status { OPEN, CLOSED }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.OPEN;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "opened_by", nullable = false)
    private User openedBy;

    @Column(name = "opened_at", nullable = false)
    private LocalDateTime openedAt;

    @Column(name = "opening_cash", nullable = false)
    private long openingCash;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closed_by")
    private User closedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    // ----- Số liệu chụp lại lúc đóng ca (ca đang mở thì null, ShiftService tính "sống") -----
    @Column(name = "cash_sales")
    private Long cashSales;

    @Column(name = "cash_in")
    private Long cashIn;

    @Column(name = "cash_out")
    private Long cashOut;

    @Column(name = "expected_cash")
    private Long expectedCash;

    @Column(name = "counted_cash")
    private Long countedCash;

    private Long difference;

    private String note;
}
