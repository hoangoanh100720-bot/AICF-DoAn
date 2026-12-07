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

public final class HrDtos {

    private HrDtos() {
    }

    public record AttendanceResponse(Long id, Long userId, String fullName, LocalDate workDate,
                                     LocalDateTime checkIn, LocalDateTime checkOut, boolean onBreak,
                                     int breakMinutes, int lateMinutes, int earlyMinutes, Integer workedMinutes,
                                     @Schema(type = "string", example = "07:00", description = "Giờ ca đã phân; null = hôm đó không có lịch ca")
                                     LocalTime shiftStart,
                                     @Schema(type = "string", example = "13:00") LocalTime shiftEnd,
                                     @Schema(description = "Số lần bấm nhầm Ra ca rồi Vào ca lại") int reopenCount) {

        public static AttendanceResponse of(Attendance a) {
            return new AttendanceResponse(a.getId(), a.getUser().getId(), a.getUser().getFullName(), a.getWorkDate(),
                    a.getCheckIn(), a.getCheckOut(), a.getBreakStart() != null, a.getBreakMinutes(),
                    a.getLateMinutes(), a.getEarlyMinutes(), a.getWorkedMinutes(),
                    a.getShiftStart(), a.getShiftEnd(), a.getReopenCount());
        }
    }

    public record TodayResponse(@Schema(example = "WORKING") String state, AttendanceResponse record,
                                ScheduleResponse schedule,
                                @Schema(description = "Đã ra ca nhưng còn trong giờ ca đã phân: được Vào ca lại") boolean canResume,
                                @Schema(description = "Lý do không vào lại được (khi đã ra ca)") String resumeNote) {
    }

    public record MonthRow(Long userId, String fullName, Role role, String roleLabel,
                           int days, int workedMinutes, int lateCount, int lateMinutes, int earlyCount,
                           long hourlyRate, long salary, long advances, long netPay) {
    }

    public record MonthReport(@Schema(example = "2026-12") String month, List<MonthRow> rows, List<AttendanceResponse> days) {
    }

    public record RatesRequest(@NotNull(message = "gửi bảng lương giờ")
                               @Schema(example = "{\"CASHIER\":25000,\"BARISTA\":27000,\"MANAGER\":35000}") Map<Role, Long> rates) {
    }

    public record TodayBoard(int scheduled, int checkedIn, int working, int onBreak, int late,
                             List<AttendanceResponse> records) {
    }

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

    public record CopyWeekRequest(@Schema(example = "2026-11-30") @NotNull(message = "chọn ngày đầu tuần") LocalDate fromDate) {
    }

    public record CopyWeekResult(int copied, @Schema(description = "Ngày đích đã có lịch của người đó -> giữ nguyên") int skipped) {
    }

    public record CreateRequest(
            @Schema(example = "LEAVE") @NotNull(message = "chọn loại đơn") StaffRequest.Type type,
            @Schema(example = "2026-12-10") LocalDate fromDate,
            @Schema(example = "2026-12-11") LocalDate toDate,
            @Schema(example = "500000") Long amount,
            @Schema(example = "Về quê có việc") @NotBlank(message = "ghi lý do") @Size(max = 300) String reason) {
    }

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
