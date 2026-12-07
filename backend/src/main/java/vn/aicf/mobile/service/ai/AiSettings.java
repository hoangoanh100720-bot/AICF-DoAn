package vn.aicf.mobile.service.ai;

import org.springframework.stereotype.Component;
import vn.aicf.mobile.config.AppProperties;
import vn.aicf.mobile.service.SettingsService;

@Component
public class AiSettings {

    private final SettingsService settings;
    private final AppProperties.Ai defaults;

    public AiSettings(SettingsService settings, AppProperties props) {
        this.settings = settings;
        this.defaults = props.ai();
    }

    public String geminiKey() {
        return settings.get(SettingsService.AI_GEMINI_KEY, defaults.geminiApiKey()).trim();
    }

    public String geminiModel() {
        return settings.get(SettingsService.AI_GEMINI_MODEL, defaults.geminiModel()).trim();
    }
}
