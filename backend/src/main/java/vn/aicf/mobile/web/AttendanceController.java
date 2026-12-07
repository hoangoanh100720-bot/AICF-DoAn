package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.service.AttendanceService;
import vn.aicf.mobile.web.dto.HrDtos.MonthReport;
import vn.aicf.mobile.web.dto.HrDtos.RatesRequest;
import vn.aicf.mobile.web.dto.HrDtos.TodayResponse;

import java.time.YearMonth;
import java.util.Map;

@Tag(name = "16. Chấm công", description = "Vào ca, nghỉ giữa ca, ra ca; bảng công và lương tháng")
@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private static final String STAFF = "hasAuthority('PERM_ATTENDANCE')";
    private static final String HR = "hasAuthority('PERM_HR_MANAGE')";

    private final AttendanceService attendance;

    public AttendanceController(AttendanceService attendance) {
        this.attendance = attendance;
    }

    @PostMapping("/check-in")
    @PreAuthorize(STAFF)
    @Operation(summary = "Vào ca / vào ca lại (ATTENDANCE)",
            description = "Có lịch ca mà trễ quá 5 phút thì ghi lateMinutes (dưới 5 phút = đúng giờ). "
                    + "Đã ra ca (bấm nhầm) thì vào lại được nếu hôm nay có ca trong lịch và chưa hết giờ ca: "
                    + "khoảng đã ra không tính công, quản lý được báo. Đang trong ca / hết giờ ca / không có lịch -> 409.")
    public TodayResponse checkIn(@AuthenticationPrincipal AuthUser me) {
        return attendance.checkIn(me);
    }

    @PostMapping("/break")
    @PreAuthorize(STAFF)
    @Operation(summary = "Bắt đầu nghỉ giữa ca / làm tiếp (ATTENDANCE)")
    public TodayResponse toggleBreak(@AuthenticationPrincipal AuthUser me) {
        return attendance.toggleBreak(me);
    }

    @PostMapping("/check-out")
    @PreAuthorize(STAFF)
    @Operation(summary = "Ra ca (ATTENDANCE)", description = "Đang nghỉ giữa ca thì tự kết thúc nghỉ. Chưa vào ca / đã ra ca -> 409.")
    public TodayResponse checkOut(@AuthenticationPrincipal AuthUser me) {
        return attendance.checkOut(me);
    }

    @GetMapping("/today")
    @PreAuthorize(STAFF)
    @Operation(summary = "Chấm công hôm nay của tôi: NOT_IN / WORKING / ON_BREAK / DONE + lịch ca (ATTENDANCE)")
    public TodayResponse today(@AuthenticationPrincipal AuthUser me) {
        return attendance.today(me);
    }

    @GetMapping("/month")
    @PreAuthorize(STAFF + " or " + HR)
    @Operation(summary = "Bảng công + lương tháng (ATTENDANCE: của tôi; HR_MANAGE: cả quán)",
            description = "Lương = phút làm / 60 x lương giờ của vai trò; thực lĩnh = lương - tạm ứng đã duyệt trong tháng.")
    public MonthReport month(@AuthenticationPrincipal AuthUser me,
                             @Parameter(description = "Tháng dạng YYYY-MM, mặc định tháng này", example = "2026-12")
                             @RequestParam(required = false) YearMonth month,
                             @Parameter(description = "Xem chi tiết từng ngày của người này (chỉ HR_MANAGE)")
                             @RequestParam(required = false) Long userId) {
        return attendance.month(me, month == null ? YearMonth.now() : month, userId);
    }

    @GetMapping("/rates")
    @PreAuthorize(HR)
    @Operation(summary = "Lương giờ theo vai trò, đồng / giờ (HR_MANAGE)")
    public Map<Role, Long> rates() {
        return attendance.rates();
    }

    @PutMapping("/rates")
    @PreAuthorize(HR)
    @Operation(summary = "Sửa lương giờ; vai trò nào không gửi thì giữ nguyên (HR_MANAGE)")
    public Map<Role, Long> updateRates(@Valid @RequestBody RatesRequest request) {
        return attendance.updateRates(request.rates());
    }
}
