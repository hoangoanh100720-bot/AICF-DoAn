package vn.aicf.mobile.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class SettingsDtos {

    private SettingsDtos() {
    }

    public record ShopInfo(String name, String address, String hours, Boolean openNow, boolean firebaseEnabled, String aiMode) {
    }

    public record ShopInfoRequest(@Size(max = 100) String name, @Size(max = 200) String address, @Size(max = 100) String hours) {
    }

    public record AiSettingsRequest(
            @Size(max = 300) String geminiApiKey,
            @Size(max = 100) String geminiModel) {
    }

    public record BankSettings(String bankBin, String bankName, String accountNo, String accountName, boolean configured) {
    }

    public record BankSettingsRequest(
            @Schema(example = "970436") @Pattern(regexp = "(\\d{6})?", message = "mã BIN gồm 6 chữ số") String bankBin,
            @Schema(example = "Vietcombank") @Size(max = 60) String bankName,
            @Schema(example = "0123456789") @Pattern(regexp = "([0-9A-Za-z]{4,19})?", message = "số tài khoản 4-19 chữ số / chữ cái, không dấu cách") String accountNo,
            @Schema(example = "NGUYEN VAN AN") @Size(max = 60) String accountName,
            @Schema(example = "false") Boolean fromSePay) {
    }

    public record AiSettingsResponse(String geminiModel, boolean geminiKeySet) {
    }

    public record MailSettings(@Schema(example = "aicf.coffee@gmail.com") String gmail,
                               @Schema(description = "Đã có Gmail + mật khẩu ứng dụng: quên mật khẩu gửi được email") boolean ready) {
    }

    public record MailSettingsRequest(
            @Schema(example = "aicf.coffee@gmail.com") @Email(message = "không đúng định dạng email") String gmail,
            @Schema(description = "Mật khẩu ứng dụng 16 ký tự của Gmail; để trống = giữ mật khẩu đã lưu") @Size(max = 40) String appPassword,
            @Schema(description = "true = tắt gửi thư (xóa mật khẩu ứng dụng đã lưu)") Boolean clear) {
    }
}
