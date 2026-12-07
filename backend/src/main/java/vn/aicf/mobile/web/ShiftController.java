package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.config.AuthUser;
import vn.aicf.mobile.service.ShiftService;
import vn.aicf.mobile.web.dto.ShiftDtos.CloseRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.EntryRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.OpenRequest;
import vn.aicf.mobile.web.dto.ShiftDtos.ShiftResponse;

import java.util.List;

@Tag(name = "15. Ca làm & két", description = "Mở ca, thu chi két, đóng ca đếm tiền, lịch sử ca")
@RestController
@RequestMapping("/api/shifts")
public class ShiftController {

    private static final String CASHIER = "hasAuthority('PERM_SHIFT_OPEN')";
    private static final String MANAGER = "hasAuthority('PERM_SHIFT_MANAGE')";

    private final ShiftService shifts;

    public ShiftController(ShiftService shifts) {
        this.shifts = shifts;
    }

    @PostMapping("/open")
    @PreAuthorize(CASHIER)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Mở ca: nhập tiền đầu ca (SHIFT_OPEN)", description = "Quán 1 két: đang có ca mở thì 409.")
    public ShiftResponse open(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody OpenRequest request) {
        return shifts.open(me, request);
    }

    @GetMapping("/current")
    @PreAuthorize(CASHIER + " or " + MANAGER)
    @Operation(summary = "Ca đang mở: tiền đầu ca, bán tiền mặt, thu / chi, két phải có (SHIFT_OPEN, SHIFT_MANAGE)",
            description = "Chưa mở ca -> 204 (không có nội dung), app hiện ô Mở ca.")
    public ResponseEntity<ShiftResponse> current() {
        return shifts.currentShift().map(ResponseEntity::ok).orElse(ResponseEntity.noContent().build());
    }

    @PostMapping("/current/entries")
    @PreAuthorize(CASHIER)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Thu thêm / chi ra từ két, bắt buộc lý do (SHIFT_OPEN)")
    public ShiftResponse addEntry(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody EntryRequest request) {
        return shifts.addEntry(me, request);
    }

    @PostMapping("/current/close")
    @PreAuthorize(CASHIER)
    @Operation(summary = "Đóng ca: nhập tiền đếm được, máy tính chênh lệch (SHIFT_OPEN)",
            description = "Chênh lệch = đếm được - (đầu ca + bán tiền mặt + thu thêm - chi ra). Lệch khác 0 thì báo quản lý.")
    public ShiftResponse close(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody CloseRequest request) {
        return shifts.close(me, request);
    }

    @GetMapping
    @PreAuthorize(MANAGER)
    @Operation(summary = "Lịch sử ca, mới nhất trước (SHIFT_MANAGE)")
    public List<ShiftResponse> history(@RequestParam(defaultValue = "30") int limit) {
        return shifts.history(limit);
    }

    @GetMapping("/{id}")
    @PreAuthorize(MANAGER)
    @Operation(summary = "Chi tiết 1 ca (SHIFT_MANAGE)")
    public ShiftResponse get(@PathVariable Long id) {
        return shifts.get(id);
    }
}
