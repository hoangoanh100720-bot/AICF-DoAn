package vn.aicf.mobile.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import vn.aicf.mobile.common.ApiException;
import vn.aicf.mobile.web.dto.SettingsDtos.MailSettings;

import java.io.UnsupportedEncodingException;
import java.util.Locale;
import java.util.Properties;

// Gửi thư qua Gmail của quán (SMTP + "Mật khẩu ứng dụng" 16 ký tự). Mỗi lần gửi là 1 lượt gọi mạng
// tới Google: gọi NGOÀI giao dịch CSDL (CSDL SQLite chỉ có 1 kết nối, xem application.yml).
@Service
public class MailService {

    private static final String SMTP_HOST = "smtp.gmail.com";
    private static final int SMTP_PORT = 587;
    private static final String TIMEOUT_MS = "15000";

    private final SettingsService settings;

    public MailService(SettingsService settings) {
        this.settings = settings;
    }

    public boolean ready() {
        return !settings.get(SettingsService.MAIL_GMAIL, "").isBlank()
                && !settings.get(SettingsService.MAIL_APP_PASSWORD, "").isBlank();
    }

    public MailSettings view() {
        return new MailSettings(settings.get(SettingsService.MAIL_GMAIL, ""), ready());
    }

    public void send(String to, String subject, String text) {
        if (!ready()) {
            throw ApiException.conflict("Quán chưa cài Gmail gửi thư (Cài đặt → Email gửi thư)");
        }
        send(settings.get(SettingsService.MAIL_GMAIL, ""), settings.get(SettingsService.MAIL_APP_PASSWORD, ""), to, subject, text);
    }

    // Gửi thử tới chính Gmail đó trước, gửi được mới lưu: sai mật khẩu ứng dụng thì báo ngay lúc cài, không phải lúc nhân viên quên mật khẩu.
    public MailSettings configure(String gmail, String appPassword) {
        String from = gmail.trim().toLowerCase(Locale.ROOT);
        String pass = appPassword == null || appPassword.isBlank()
                ? settings.get(SettingsService.MAIL_APP_PASSWORD, "")
                : appPassword.replace(" ", "");
        if (pass.isBlank()) {
            throw ApiException.badRequest("Nhập Mật khẩu ứng dụng của Gmail (16 ký tự)");
        }
        send(from, pass, from, "Email gửi thư của " + shopName() + " đã hoạt động",
                "Gmail này sẽ gửi mật khẩu mới cho nhân viên khi họ bấm \"Quên mật khẩu\" trên app " + shopName() + ".");
        settings.set(SettingsService.MAIL_GMAIL, from);
        settings.set(SettingsService.MAIL_APP_PASSWORD, pass);
        return view();
    }

    public void clear() {
        settings.set(SettingsService.MAIL_APP_PASSWORD, "");
    }

    public String shopName() {
        return settings.get(SettingsService.SHOP_NAME, "AICF Coffee");
    }

    private void send(String from, String pass, String to, String subject, String text) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(SMTP_HOST);
        sender.setPort(SMTP_PORT);
        sender.setUsername(from);
        sender.setPassword(pass);
        sender.setDefaultEncoding("UTF-8");
        Properties p = sender.getJavaMailProperties();
        p.put("mail.smtp.auth", "true");
        p.put("mail.smtp.starttls.enable", "true");
        p.put("mail.smtp.starttls.required", "true");
        p.put("mail.smtp.connectiontimeout", TIMEOUT_MS);
        p.put("mail.smtp.timeout", TIMEOUT_MS);
        p.put("mail.smtp.writetimeout", TIMEOUT_MS);
        try {
            MimeMessage msg = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(msg, false, "UTF-8");
            h.setFrom(from, shopName());
            h.setTo(to);
            h.setSubject(subject);
            h.setText(text, false);
            sender.send(msg);
        } catch (MailAuthenticationException e) {
            throw ApiException.badRequest("Gmail từ chối đăng nhập: kiểm tra địa chỉ Gmail và Mật khẩu ứng dụng "
                    + "(myaccount.google.com → Bảo mật → Xác minh 2 bước → Mật khẩu ứng dụng)");
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            throw ApiException.unavailable("Không gửi được email tới " + to + ", thử lại sau");
        }
    }
}
