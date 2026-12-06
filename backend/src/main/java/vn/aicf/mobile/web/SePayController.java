package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.SePayService;
import vn.aicf.mobile.web.dto.SePayDtos.PaymentCheck;
import vn.aicf.mobile.web.dto.SePayDtos.SePaySettings;
import vn.aicf.mobile.web.dto.SePayDtos.SePaySettingsRequest;
import vn.aicf.mobile.web.dto.SePayDtos.SePayWebhook;

import java.util.Map;

/**
 * API THANH TOÁN SEPAY - tự xác nhận "đã thu" khi tiền chuyển khoản về (giải thích ở {@link SePayService}).
 * <pre>
 *   POST /api/payments/sepay/webhook          SePay gọi tới khi có giao dịch (header Authorization: Apikey ...)  công khai
 *   POST /api/payments/sepay/check/{orderId}  app hỏi: bill đã nhận tiền chưa (đang hiện mã QR)                   đã đăng nhập
 *   GET  /api/settings/sepay                  đã nối SePay chưa (không trả khóa)                                    SETTINGS
 *   PUT  /api/settings/sepay                  lưu API Token / khóa webhook                                          SETTINGS
 * </pre>
 */
@Tag(name = "13. Thanh toán chuyển khoản", description = "Tài khoản nhận tiền VietQR; SePay tự xác nhận khi tiền về")
@RestController
public class SePayController {

    private final SePayService sePay;

    public SePayController(SePayService sePay) {
        this.sePay = sePay;
    }

    @PostMapping(SePayService.WEBHOOK_PATH)
    @SecurityRequirements
    @Operation(summary = "SePay báo có giao dịch (webhook) - KHÔNG dùng JWT mà dùng khóa webhook",
            description = "Header Authorization: Apikey <khóa webhook đã cài>. Tiền vào có nội dung chứa mã đơn chưa thu và đủ "
                    + "số tiền -> bill được ghi đã thu bằng Chuyển khoản. Luôn trả {\"success\": true} (SePay cần câu này "
                    + "để coi là đã gửi thành công); sai khóa trả 401.")
    public Map<String, Object> webhook(@RequestHeader(value = "Authorization", required = false) String authorization,
                                       @RequestBody SePayWebhook body) {
        sePay.handleWebhook(authorization, body);
        return Map.of("success", true);
    }

    @PostMapping("/api/payments/sepay/check/{orderId}")
    @Operation(summary = "Bill đã nhận tiền chuyển khoản chưa (app gọi vài giây 1 lần khi đang hiện mã QR)",
            description = "Có API Token thì máy chủ hỏi SePay giao dịch gần đây rồi đối chiếu (hỏi SePay tối đa 1 lần / 3 giây).")
    public PaymentCheck check(@PathVariable Long orderId) {
        return sePay.check(orderId);
    }

    @GetMapping("/api/settings/sepay")
    @Operation(summary = "Đã nối SePay chưa - chỉ cho biết có khóa hay không (SETTINGS)")
    public SePaySettings settings() {
        return sePay.status();
    }

    @PutMapping("/api/settings/sepay")
    @Operation(summary = "Lưu API Token / khóa webhook SePay; ô trống = giữ nguyên, clear = true để tắt (SETTINGS)",
            description = "API Token mới được thử gọi SePay trước khi lưu: sai token trả 400.")
    public SePaySettings updateSettings(@Valid @RequestBody SePaySettingsRequest r) {
        return sePay.update(r.apiToken(), r.webhookKey(), Boolean.TRUE.equals(r.clear()));
    }
}
