package vn.aicf.mobile.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import vn.aicf.mobile.config.AppProperties;
import vn.aicf.mobile.domain.User;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

// Chủ quán muốn xem lại mật khẩu của nhân viên, mà BCrypt thì không giải ngược được:
// lưu thêm 1 bản mã hóa AES-GCM, khóa nằm trong file data/password.key (không vào CSDL, không vào Git).
@Service
public class
PasswordVault {

    private static final int IV_BYTES = 12;
    private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int NEW_PASSWORD_LENGTH = 8;

    private final PasswordEncoder encoder;
    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public PasswordVault(PasswordEncoder encoder, AppProperties props) {
        this.encoder = encoder;
        this.key = new SecretKeySpec(loadKey(Path.of(props.dataDir(), "password.key")), "AES");
    }

    public void store(User u, String plain) {
        u.setPasswordHash(encoder.encode(plain));
        u.setPasswordEnc(encrypt(plain));
    }

    public String reveal(User u) {
        if (u.getPasswordEnc() == null) {
            return null;
        }
        try {
            ByteBuffer buf = ByteBuffer.wrap(Base64.getDecoder().decode(u.getPasswordEnc()));
            byte[] iv = new byte[IV_BYTES];
            buf.get(iv);
            byte[] data = new byte[buf.remaining()];
            buf.get(data);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(c.doFinal(data), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return null;   // file khóa bị thay -> coi như chưa biết, chủ quán cấp lại mật khẩu
        }
    }

    // Bỏ các ký tự dễ đọc nhầm (0/o, 1/l/i) vì nhân viên gõ lại từ email trên điện thoại
    public String newPassword() {
        StringBuilder sb = new StringBuilder(NEW_PASSWORD_LENGTH);
        for (int i = 0; i < NEW_PASSWORD_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    private String encrypt(String plain) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
            byte[] data = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + data.length).put(iv).put(data).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Không mã hóa được mật khẩu", e);
        }
    }

    private byte[] loadKey(Path file) {
        try {
            if (Files.exists(file)) {
                return Base64.getDecoder().decode(Files.readString(file).trim());
            }
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, Base64.getEncoder().encodeToString(bytes));
            return bytes;
        } catch (IOException e) {
            throw new IllegalStateException("Không đọc/ghi được " + file, e);
        }
    }
}
