package vn.aicf.mobile.web.dto;

import jakarta.validation.constraints.Size;
import vn.aicf.mobile.web.dto.OrderDtos.OrderResponse;

/** DTO cho SePay: tự xác nhận "đã thu" khi tiền chuyển khoản về tài khoản quán. */
public final class SePayDtos {

    private SePayDtos() {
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

    /** Cấu hình SePay trả về: chỉ cho biết ĐÃ CÓ API Token hay chưa, không trả token. */
    public record SePaySettings(boolean apiTokenSet) {
    }

    /**
     * PUT /api/settings/sepay. Ô để trống = giữ nguyên token cũ; clear = true để tắt SePay (xóa token).
     *
     * @param apiToken API Token tạo ở my.sepay.vn → Cấu hình công ty → API Access (máy chủ thử gọi SePay trước khi lưu)
     */
    public record SePaySettingsRequest(
            @Size(max = 200) String apiToken,
            Boolean clear) {
    }
}
