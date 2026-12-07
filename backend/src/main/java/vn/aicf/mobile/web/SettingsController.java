package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.service.MailService;
import vn.aicf.mobile.service.SettingsService;
import vn.aicf.mobile.service.ai.ChatService;
import vn.aicf.mobile.service.firebase.FirebaseService;
import vn.aicf.mobile.web.dto.SettingsDtos.MailSettings;
import vn.aicf.mobile.web.dto.SettingsDtos.MailSettingsRequest;
import vn.aicf.mobile.web.dto.SettingsDtos.ShopInfo;
import vn.aicf.mobile.web.dto.SettingsDtos.ShopInfoRequest;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

@Tag(name = "10. Hệ thống & cài đặt", description = "Kiểm tra máy chủ, thông tin quán; chủ quán sửa thông tin quán")
@RestController
public class SettingsController {

    private final SettingsService settings;
    private final ChatService chat;
    private final FirebaseService firebase;
    private final MailService mail;

    public SettingsController(SettingsService settings, ChatService chat, FirebaseService firebase, MailService mail) {
        this.settings = settings;
        this.chat = chat;
        this.firebase = firebase;
        this.mail = mail;
    }

    @GetMapping("/api/health")
    @SecurityRequirements
    @Operation(summary = "Kiểm tra máy chủ (app gọi khi nhập địa chỉ máy chủ)")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "time", LocalDateTime.now().toString());
    }

    @GetMapping("/api/shop")
    @SecurityRequirements
    @Operation(summary = "Thông tin quán, đang mở cửa không (openNow) và tính năng đang bật")
    public ShopInfo shop() {
        return new ShopInfo(
                settings.get(SettingsService.SHOP_NAME, "AICF Coffee"),
                settings.get(SettingsService.SHOP_ADDRESS, ""),
                settings.get(SettingsService.SHOP_HOURS, ""),
                SettingsService.openNow(settings.get(SettingsService.SHOP_HOURS, ""), LocalTime.now()),
                firebase.isEnabled(),
                chat.llmReady() ? "LLM" : "OFFLINE");
    }

    @PutMapping("/api/settings/shop")
    @Operation(summary = "Sửa thông tin quán (SETTINGS)")
    public ShopInfo updateShop(@Valid @RequestBody ShopInfoRequest r) {
        if (r.name() != null && !r.name().isBlank()) {
            settings.set(SettingsService.SHOP_NAME, r.name());
        }
        if (r.address() != null) {
            settings.set(SettingsService.SHOP_ADDRESS, r.address());
        }
        if (r.hours() != null) {
            settings.set(SettingsService.SHOP_HOURS, r.hours());
        }
        return shop();
    }

    @GetMapping("/api/settings/mail")
    @Operation(summary = "Gmail gửi thư cho chức năng Quên mật khẩu (SETTINGS). Không trả lại mật khẩu ứng dụng")
    public MailSettings getMail() {
        return mail.view();
    }

    @PutMapping("/api/settings/mail")
    @Operation(summary = "Cài Gmail gửi thư (SETTINGS)",
            description = "Máy chủ gửi thử 1 email tới chính Gmail đó; gửi được mới lưu. clear = true: tắt gửi thư.")
    public MailSettings updateMail(@Valid @RequestBody MailSettingsRequest r) {
        if (Boolean.TRUE.equals(r.clear())) {
            mail.clear();
            return mail.view();
        }
        if (r.gmail() == null || r.gmail().isBlank()) {
            throw ApiException.badRequest("Nhập địa chỉ Gmail gửi thư");
        }
        return mail.configure(r.gmail(), r.appPassword());
    }
}
