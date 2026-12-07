package vn.aicf.mobile.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.domain.AppSetting;
import vn.aicf.mobile.repository.AppSettingRepository;

import java.time.LocalTime;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SettingsService {

    public static final String SHOP_NAME = "shop.name";
    public static final String SHOP_ADDRESS = "shop.address";
    public static final String SHOP_HOURS = "shop.hours";
    public static final String AI_GEMINI_KEY = "ai.gemini_api_key";
    public static final String AI_GEMINI_MODEL = "ai.gemini_model";
    public static final String BANK_BIN = "bank.bin";
    public static final String BANK_NAME = "bank.name";
    public static final String BANK_ACCOUNT = "bank.account";
    public static final String BANK_HOLDER = "bank.holder";
    // SePay: tự xác nhận "đã thu" khi tiền chuyển khoản về (API Token bí mật, không bao giờ trả lại cho app)
    public static final String SEPAY_API_TOKEN = "sepay.api_token";
    public static final String MAIL_GMAIL = "mail.gmail";
    public static final String MAIL_APP_PASSWORD = "mail.app_password";

    private final AppSettingRepository repository;

    public SettingsService(AppSettingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public String get(String key, String defaultValue) {
        return repository.findById(key)
                .map(AppSetting::getValue)
                .filter(v -> v != null && !v.isBlank())
                .orElse(defaultValue == null ? "" : defaultValue);
    }

    @Transactional
    public void set(String key, String value) {
        AppSetting s = repository.findById(key).orElseGet(() -> new AppSetting(key, null));
        s.setValue(value == null ? "" : value.trim());
        repository.save(s);
    }

    private static final Pattern HOURS = Pattern.compile("(\\d{1,2})[:hH](\\d{2})?\\s*[-–]\\s*(\\d{1,2})[:hH](\\d{2})?");

    public static Boolean openNow(String hours, LocalTime now) {
        if (hours == null) {
            return null;
        }
        Matcher m = HOURS.matcher(hours);
        if (!m.find()) {
            return null;
        }
        try {
            LocalTime open = LocalTime.of(Integer.parseInt(m.group(1)) % 24, m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
            LocalTime close = LocalTime.of(Integer.parseInt(m.group(3)) % 24, m.group(4) == null ? 0 : Integer.parseInt(m.group(4)));
            return close.isAfter(open)
                    ? !now.isBefore(open) && now.isBefore(close)
                    : !now.isBefore(open) || now.isBefore(close);   // mở qua nửa đêm
        } catch (java.time.DateTimeException e) {
            return null;   // vd "25:00"
        }
    }
}
