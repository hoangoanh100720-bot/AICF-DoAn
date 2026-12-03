package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;

/** DTO cho SePay: tự xác nhận "đã thu" khi tiền chuyển khoản về tài khoản quán. */
public final class SePayDtos {

    private SePayDtos() {
    }

    /**
     * Dữ liệu SePay GỬI TỚI máy chủ (webhook) mỗi khi tài khoản ngân hàng có giao dịch.
     * Tên trường đúng như tài liệu SePay (docs.sepay.vn/tich-hop-webhooks.html).
     *
     * @param id             mã giao dịch bên SePay (dùng chống xử lý trùng)
     * @param content        nội dung chuyển khoản khách gõ / mã QR điền sẵn, vd "DH202611040007"
     * @param transferType   "in" = tiền vào, "out" = tiền ra
     * @param transferAmount số tiền
     * @param referenceCode  mã giao dịch của ngân hàng
     */
    public record SePayWebhook(
            @Schema(example = "92704") Long id,
            @Schema(example = "Vietcombank") String gateway,
            @Schema(example = "2026-12-03 10:15:00") String transactionDate,
            @Schema(example = "0123456789") String accountNumber,
            String subAccount,
            String code,
            @Schema(example = "DH202612030007 chuyen tien") String content,
            @Schema(example = "in") String transferType,
            String description,
            @Schema(example = "103000") Long transferAmount,
            Long accumulated,
            @Schema(example = "FT26337123456") String referenceCode) {
    }

    /**
     * Kết quả kiểm tra tiền về cho 1 bill (app gọi vài giây 1 lần khi đang hiện mã QR).
     *
     * @param paid        bill đã được ghi "đã thu" chưa
     * @param autoConfirm quán đã nối SePay chưa (chưa nối thì app thôi hỏi, nhân viên bấm xác nhận tay)
     * @param message     dòng trạng thái hiện dưới mã QR
     */
    public record PaymentCheck(boolean paid, boolean autoConfirm, String message, OrderResponse order) {
    }

    /** Cấu hình SePay trả về: chỉ cho biết ĐÃ CÓ khóa hay chưa, không trả khóa. */
    public record SePaySettings(boolean apiTokenSet, boolean webhookKeySet,
                                @Schema(example = "/api/payments/sepay/webhook") String webhookPath) {
    }

    /**
     * PUT /api/settings/sepay. Ô để trống = giữ nguyên khóa cũ; clear = true để tắt SePay (xóa cả 2 khóa).
     *
     * @param apiToken   API Token tạo ở my.sepay.vn → Cấu hình công ty → API Access (máy chủ thử gọi SePay trước khi lưu)
     * @param webhookKey khóa "API Key" nhập ở bước Bảo mật khi tạo webhook trên my.sepay.vn
     */
    public record SePaySettingsRequest(
            @Size(max = 200) String apiToken,
            @Size(max = 200) String webhookKey,
            Boolean clear) {
    }
}
