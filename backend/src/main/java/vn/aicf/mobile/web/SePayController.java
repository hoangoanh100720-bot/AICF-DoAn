package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.SePayService;
import vn.aicf.mobile.web.dto.SePayDtos.PaymentCheck;
import vn.aicf.mobile.web.dto.SePayDtos.SePaySettings;
import vn.aicf.mobile.web.dto.SePayDtos.SePaySettingsRequest;

/**
 * API THANH TOÁN SEPAY - tự xác nhận "đã thu" khi tiền chuyển khoản về (giải thích ở {@link SePayService}).
 * <pre>
 *   POST /api/payments/sepay/check/{orderId}  app hỏi: bill đã nhận tiền chưa (đang hiện mã QR)   đã đăng nhập
 *   GET  /api/settings/sepay                  đã nối SePay chưa (không trả token)                  SETTINGS
 *   PUT  /api/settings/sepay                  lưu / xóa API Token                                   SETTINGS
 * </pre>
 */
@Tag(name = "13. Thanh toán chuyển khoản", description = "Tài khoản nhận tiền VietQR; SePay tự xác nhận khi tiền về")
@RestController
public class SePayController {

    private final SePayService sePay;

    public SePayController(SePayService sePay) {
        this.sePay = sePay;
    }

    @PostMapping("/api/payments/sepay/check/{orderId}")
    @Operation(summary = "Bill đã nhận tiền chuyển khoản chưa (app gọi vài giây 1 lần khi đang hiện mã QR)",
            description = "Có API Token thì máy chủ hỏi SePay giao dịch gần đây rồi đối chiếu (hỏi SePay tối đa 1 lần / 3 giây).")
    public PaymentCheck check(@PathVariable Long orderId) {
        return sePay.check(orderId);
    }

    @GetMapping("/api/settings/sepay")
    @Operation(summary = "Đã nối SePay chưa - chỉ cho biết có API Token hay không (SETTINGS)")
    public SePaySettings settings() {
        return sePay.status();
    }

    @PutMapping("/api/settings/sepay")
    @Operation(summary = "Lưu API Token SePay; ô trống = giữ nguyên, clear = true để tắt (SETTINGS)",
            description = "API Token mới được thử gọi SePay trước khi lưu: sai token trả 400. Lưu xong máy chủ tự lấy "
                    + "tài khoản ngân hàng đã liên kết trên SePay làm tài khoản nhận tiền VietQR.")
    public SePaySettings updateSettings(@Valid @RequestBody SePaySettingsRequest r) {
        return sePay.update(r.apiToken(), Boolean.TRUE.equals(r.clear()));
    }
}
