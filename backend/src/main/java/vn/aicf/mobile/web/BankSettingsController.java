package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.SettingsService;
import vn.aicf.mobile.service.VietQrService;
import vn.aicf.mobile.web.dto.SettingsDtos.BankSettings;
import vn.aicf.mobile.web.dto.SettingsDtos.BankSettingsRequest;

import java.util.Locale;

/**
 * API TÀI KHOẢN NHẬN TIỀN CHUYỂN KHOẢN (in lên mã VietQR khi thu tiền).                  [Khối 5 - TV3]
 * <pre>
 *   GET /api/settings/bank   tài khoản nhận tiền hiện tại                                      SETTINGS
 *   PUT /api/settings/bank   sửa tài khoản nhận tiền (ô nào gửi null = giữ nguyên)             SETTINGS
 * </pre>
 * Tách khỏi SettingsController để cả khối Thanh toán (VietQR, SePay, cài tài khoản) nằm trọn trong phần của 1 người.
 * Giá trị lưu ở bảng app_settings (khóa BANK_*), VietQrService đọc ra khi vẽ mã QR.
 */
@Tag(name = "13. Thanh toán chuyển khoản", description = "Tài khoản nhận tiền VietQR; SePay tự xác nhận khi tiền về")
@RestController
public class BankSettingsController {

    private final SettingsService settings;
    private final VietQrService vietQr;

    public BankSettingsController(SettingsService settings, VietQrService vietQr) {
        this.settings = settings;
        this.vietQr = vietQr;
    }

    @GetMapping("/api/settings/bank")
    @Operation(summary = "Tài khoản nhận tiền chuyển khoản - in lên mã VietQR khi thu tiền (SETTINGS)")
    public BankSettings getBank() {
        return vietQr.bank();
    }

    @PutMapping("/api/settings/bank")
    @Operation(summary = "Sửa tài khoản nhận tiền chuyển khoản (SETTINGS)",
            description = "bankBin: mã BIN 6 số của ngân hàng (970436 Vietcombank, 970415 VietinBank, 970418 BIDV, 970422 MB...). "
                    + "Tên chủ tài khoản viết HOA không dấu như trên thẻ.")
    public BankSettings updateBank(@Valid @RequestBody BankSettingsRequest r) {
        if (r.bankBin() != null) {
            settings.set(SettingsService.BANK_BIN, r.bankBin());
        }
        if (r.bankName() != null) {
            settings.set(SettingsService.BANK_NAME, r.bankName());
        }
        if (r.accountNo() != null) {
            settings.set(SettingsService.BANK_ACCOUNT, r.accountNo());
        }
        if (r.accountName() != null) {
            // Ngân hàng in tên chủ tài khoản chữ HOA -> lưu chữ hoa để khách đối chiếu khi quét mã
            settings.set(SettingsService.BANK_HOLDER, r.accountName().toUpperCase(Locale.ROOT));
        }
        return vietQr.bank();
    }
}
