package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.domain.Attendance;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.StaffRequest;
import vn.aicf.mobile.domain.WorkSchedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/** DTO cho 2 nhóm API /api/attendance (chấm công) và /api/hr (lịch ca, đơn từ).            [Khối 10 - TV4] */
public final class HrDtos {

    private HrDtos() {
    }

    // ============================== Chấm công ==============================

    /** 1 ngày chấm công. onBreak = đang nghỉ giữa ca. */
    public record AttendanceResponse(Long id, Long userId, String fullName, LocalDate workDate,
                                     LocalDateTime checkIn, LocalDateTime checkOut, boolean onBreak,
                                     int breakMinutes, int lateMinutes, int earlyMinutes, Integer workedMinutes) {

        public static AttendanceResponse of(Attendance a) {
            return new AttendanceResponse(a.getId(), a.getUser().getId(), a.getUser().getFullName(), a.getWorkDate(),
                    a.getCheckIn(), a.getCheckOut(), a.getBreakStart() != null, a.getBreakMinutes(),
                    a.getLateMinutes(), a.getEarlyMinutes(), a.getWorkedMinutes());
        }
    }

    /**
     * Màn Chấm công của tôi hôm nay.
     * state: NOT_IN (chưa vào ca) | WORKING (đang làm) | ON_BREAK (đang nghỉ giữa ca) | DONE (đã ra ca).
     */
    public record TodayResponse(@Schema(example = "WORKING") String state, AttendanceResponse record,
                                ScheduleResponse schedule) {
    }

    /** 1 dòng bảng công tháng: tổng giờ, đi trễ, lương = giờ x lương giờ, trừ tạm ứng đã duyệt. */
    public record MonthRow(Long userId, String fullName, Role role, String roleLabel,
                           int days, int workedMinutes, int lateCount, int lateMinutes, int earlyCount,
                           long hourlyRate, long salary, long advances, long netPay) {
    }

    /** GET /api/attendance/month: bảng công (người có HR_MANAGE thấy cả quán) + chi tiết từng ngày của 1 người. */
    public record MonthReport(@Schema(example = "2026-12") String month, List<MonthRow> rows, List<AttendanceResponse> days) {
    }

    /** Lương giờ theo vai trò (đồng / giờ). */
    public record RatesRequest(@NotNull(message = "gửi bảng lương giờ")
                               @Schema(example = "{\"CASHIER\":25000,\"BARISTA\":27000,\"MANAGER\":35000}") Map<Role, Long> rates) {
    }

    /** Bảng chấm công hôm nay của cả quán (khối Báo cáo / AI đọc). */
    public record TodayBoard(int scheduled, int checkedIn, int working, int onBreak, int late,
                             List<AttendanceResponse> records) {
    }

    // ============================== Lịch ca ==============================

    /** PUT /api/hr/schedule: xếp / sửa ca của 1 người trong 1 ngày (đã có thì sửa). */
    public record ScheduleRequest(
            @NotNull(message = "chọn nhân viên") Long userId,
            @Schema(example = "2026-12-07") @NotNull(message = "chọn ngày") LocalDate workDate,
            @Schema(example = "07:00", type = "string") @NotNull(message = "nhập giờ bắt đầu") LocalTime startTime,
            @Schema(example = "13:00", type = "string") @NotNull(message = "nhập giờ kết thúc") LocalTime endTime,
            @Size(max = 100) String note) {
    }

    public record ScheduleResponse(Long id, Long userId, String fullName, String roleLabel, LocalDate workDate,
                                   @Schema(type = "string", example = "07:00") LocalTime startTime,
                                   @Schema(type = "string", example = "13:00") LocalTime endTime, String note) {

        public static ScheduleResponse of(WorkSchedule s) {
            return new ScheduleResponse(s.getId(), s.getUser().getId(), s.getUser().getFullName(),
                    s.getUser().getRole().label(), s.getWorkDate(), s.getStartTime(), s.getEndTime(), s.getNote());
        }
    }

    /** POST /api/hr/schedule/copy-week: chép lịch 7 ngày bắt đầu từ fromDate sang 7 ngày kế tiếp. */
    public record CopyWeekRequest(@Schema(example = "2026-11-30") @NotNull(message = "chọn ngày đầu tuần") LocalDate fromDate) {
    }

    public record CopyWeekResult(int copied, @Schema(description = "Ngày đích đã có lịch của người đó -> giữ nguyên") int skipped) {
    }

    // ============================== Đơn xin nghỉ / tạm ứng ==============================

    /** POST /api/hr/requests. LEAVE cần fromDate, toDate; ADVANCE cần amount. */
    public record CreateRequest(
            @Schema(example = "LEAVE") @NotNull(message = "chọn loại đơn") StaffRequest.Type type,
            @Schema(example = "2026-12-10") LocalDate fromDate,
            @Schema(example = "2026-12-11") LocalDate toDate,
            @Schema(example = "500000") Long amount,
            @Schema(example = "Về quê có việc") @NotBlank(message = "ghi lý do") @Size(max = 300) String reason) {
    }

    /** POST /api/hr/requests/{id}/decide. */
    public record DecideRequest(boolean approve, @Size(max = 200) String note) {
    }

    public record RequestResponse(Long id, Long userId, String fullName, StaffRequest.Type type, String typeLabel,
                                  LocalDate fromDate, LocalDate toDate, Long amount, String reason,
                                  StaffRequest.Status status, String statusLabel,
                                  String decidedByName, LocalDateTime decidedAt, String decisionNote, LocalDateTime createdAt) {

        public static RequestResponse of(StaffRequest r) {
            return new RequestResponse(r.getId(), r.getUser().getId(), r.getUser().getFullName(), r.getType(),
                    r.getType().label(), r.getFromDate(), r.getToDate(), r.getAmount(), r.getReason(),
                    r.getStatus(), r.getStatus().label(),
                    r.getDecidedBy() == null ? null : r.getDecidedBy().getFullName(), r.getDecidedAt(),
                    r.getDecisionNote(), r.getCreatedAt());
        }
    }
}
