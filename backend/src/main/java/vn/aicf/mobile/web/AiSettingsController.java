package vn.aicf.mobile.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import vn.aicf.mobile.service.SettingsService;
import vn.aicf.mobile.service.ai.AiSettings;
import vn.aicf.mobile.web.dto.SettingsDtos.AiSettingsRequest;
import vn.aicf.mobile.web.dto.SettingsDtos.AiSettingsResponse;

/**
 * API CẤU HÌNH TRỢ LÝ AI (dịch vụ Gemini / Claude, model, khóa API).                      [Khối 8 - TV5]
 * <pre>
 *   GET /api/settings/ai     cấu hình hiện tại - chỉ cho biết ĐÃ CÓ khóa hay chưa, không trả khóa   SETTINGS
 *   PUT /api/settings/ai     đổi dịch vụ / model / khóa; ô khóa để trống = giữ khóa cũ              SETTINGS
 * </pre>
 * Tách khỏi SettingsController để mọi thứ của khối AI nằm trong phần của 1 người.
 * Lưu vào app_settings (khóa AI_*); AiSettings đọc lại ở mỗi câu hỏi nên đổi xong có hiệu lực ngay.
 */
@Tag(name = "08. Chat AI", description = "Trợ lý AI trả lời dựa trên dữ liệu thật của quán (Gemini / Claude, hoặc chế độ cơ bản khi chưa có khóa API)")
@RestController
public class AiSettingsController {

    private final SettingsService settings;
    private final AiSettings ai;

    public AiSettingsController(SettingsService settings, AiSettings ai) {
        this.settings = settings;
        this.ai = ai;
    }

    @GetMapping("/api/settings/ai")
    @Operation(summary = "Cấu hình AI hiện tại (SETTINGS)")
    public AiSettingsResponse getAi() {
        return new AiSettingsResponse(ai.provider(), ai.geminiModel(), !ai.geminiKey().isBlank(),
                ai.claudeModel(), !ai.claudeKey().isBlank());
    }

    @PutMapping("/api/settings/ai")
    @Operation(summary = "Đổi cấu hình AI; khóa để trống = giữ nguyên (SETTINGS)")
    public AiSettingsResponse updateAi(@Valid @RequestBody AiSettingsRequest r) {
        if (r.provider() != null) {
            settings.set(SettingsService.AI_PROVIDER, r.provider());
        }
        // Ô khóa để trống = người dùng không gõ lại khóa -> giữ khóa cũ (app không bao giờ nhận lại khóa để điền sẵn)
        if (r.geminiApiKey() != null && !r.geminiApiKey().isBlank()) {
            settings.set(SettingsService.AI_GEMINI_KEY, r.geminiApiKey());
        }
        if (r.geminiModel() != null && !r.geminiModel().isBlank()) {
            settings.set(SettingsService.AI_GEMINI_MODEL, r.geminiModel());
        }
        if (r.claudeApiKey() != null && !r.claudeApiKey().isBlank()) {
            settings.set(SettingsService.AI_CLAUDE_KEY, r.claudeApiKey());
        }
        if (r.claudeModel() != null && !r.claudeModel().isBlank()) {
            settings.set(SettingsService.AI_CLAUDE_MODEL, r.claudeModel());
        }
        return getAi();
    }
}
