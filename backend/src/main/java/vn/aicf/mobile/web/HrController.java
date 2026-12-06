package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.domain.StaffRequest;
import vn.aicf.mobile.service.HrService;
import vn.aicf.mobile.web.dto.HrDtos.CopyWeekRequest;
import vn.aicf.mobile.web.dto.HrDtos.CopyWeekResult;
import vn.aicf.mobile.web.dto.HrDtos.CreateRequest;
import vn.aicf.mobile.web.dto.HrDtos.DecideRequest;
import vn.aicf.mobile.web.dto.HrDtos.RequestResponse;
import vn.aicf.mobile.web.dto.HrDtos.ScheduleRequest;
import vn.aicf.mobile.web.dto.HrDtos.ScheduleResponse;

import java.time.LocalDate;
import java.util.List;

/**
 * API NHÂN SỰ: LỊCH CA + ĐƠN XIN NGHỈ / TẠM ỨNG.                                            [Khối 10 - TV4]
 * <pre>
 *   GET    /api/hr/schedule?from=&to=        lịch ca (mọi người xem được, để biết mình làm ca nào)   đã đăng nhập
 *   PUT    /api/hr/schedule                  xếp / sửa ca 1 người 1 ngày                             HR_MANAGE
 *   DELETE /api/hr/schedule/{id}             bỏ 1 ca                                                 HR_MANAGE   204
 *   POST   /api/hr/schedule/copy-week        chép lịch 7 ngày sang tuần sau                          HR_MANAGE
 *   GET    /api/hr/requests/mine             đơn của tôi                                             ATTENDANCE
 *   POST   /api/hr/requests                  gửi đơn xin nghỉ / tạm ứng                              ATTENDANCE  201
 *   POST   /api/hr/requests/{id}/cancel      rút đơn chưa duyệt                                      ATTENDANCE
 *   GET    /api/hr/requests?status=PENDING   hộp duyệt                                               HR_MANAGE
 *   POST   /api/hr/requests/{id}/decide      duyệt / từ chối (không tự duyệt đơn của mình)           HR_MANAGE
 * </pre>
 */
@Tag(name = "17. Nhân sự", description = "Lịch ca làm việc, đơn xin nghỉ / tạm ứng và duyệt đơn")
@RestController
@RequestMapping("/api/hr")
public class HrController {

    private static final String STAFF = "hasAuthority('PERM_ATTENDANCE')";
    private static final String HR = "hasAuthority('PERM_HR_MANAGE')";

    private final HrService hr;

    public HrController(HrService hr) {
        this.hr = hr;
    }

    // ----------------------------- Lịch ca -----------------------------

    @GetMapping("/schedule")
    @Operation(summary = "Lịch ca trong khoảng ngày (mặc định 7 ngày từ hôm nay, tối đa 31 ngày)")
    public List<ScheduleResponse> schedule(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate f = from == null ? LocalDate.now() : from;
        return hr.schedule(f, to == null ? f.plusDays(6) : to);
    }

    @PutMapping("/schedule")
    @PreAuthorize(HR)
    @Operation(summary = "Xếp / sửa ca của 1 người trong 1 ngày; đã có ca thì sửa (HR_MANAGE)")
    public ScheduleResponse saveSchedule(@Valid @RequestBody ScheduleRequest request) {
        return hr.saveSchedule(request);
    }

    @DeleteMapping("/schedule/{id}")
    @PreAuthorize(HR)
    @Operation(summary = "Bỏ 1 ca khỏi lịch (HR_MANAGE)")
    public ResponseEntity<Void> deleteSchedule(@PathVariable Long id) {
        hr.deleteSchedule(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/schedule/copy-week")
    @PreAuthorize(HR)
    @Operation(summary = "Chép lịch 7 ngày bắt đầu từ fromDate sang tuần sau; ngày đã có ca thì giữ nguyên (HR_MANAGE)")
    public CopyWeekResult copyWeek(@Valid @RequestBody CopyWeekRequest request) {
        return hr.copyWeek(request.fromDate());
    }

    // ----------------------------- Đơn từ -----------------------------

    @GetMapping("/requests/mine")
    @PreAuthorize(STAFF)
    @Operation(summary = "Đơn xin nghỉ / tạm ứng của tôi, mới nhất trước (ATTENDANCE)")
    public List<RequestResponse> mine(@AuthenticationPrincipal AuthUser me) {
        return hr.mine(me);
    }

    @PostMapping("/requests")
    @PreAuthorize(STAFF)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Gửi đơn xin nghỉ (LEAVE: fromDate, toDate) / tạm ứng (ADVANCE: amount) (ATTENDANCE)",
            description = "Người có quyền HR_MANAGE nhận thông báo để duyệt.")
    public RequestResponse create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CreateRequest request) {
        return hr.create(me, request);
    }

    @PostMapping("/requests/{id}/cancel")
    @PreAuthorize(STAFF)
    @Operation(summary = "Rút đơn của mình khi chưa duyệt (ATTENDANCE)")
    public RequestResponse cancel(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return hr.cancel(me, id);
    }

    @GetMapping("/requests")
    @PreAuthorize(HR)
    @Operation(summary = "Hộp duyệt đơn theo trạng thái, mặc định PENDING (HR_MANAGE)")
    public List<RequestResponse> inbox(@RequestParam(defaultValue = "PENDING") StaffRequest.Status status) {
        return hr.inbox(status);
    }

    @PostMapping("/requests/{id}/decide")
    @PreAuthorize(HR)
    @Operation(summary = "Duyệt (approve = true) / từ chối đơn (HR_MANAGE)",
            description = "Duyệt đơn nghỉ thì bỏ các ca của người đó trong những ngày nghỉ. Người gửi nhận thông báo kết quả.")
    public RequestResponse decide(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                  @Valid @RequestBody DecideRequest request) {
        return hr.decide(me, id, request.approve(), request.note());
    }
}
