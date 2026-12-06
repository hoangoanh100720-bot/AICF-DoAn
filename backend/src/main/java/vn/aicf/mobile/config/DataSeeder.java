package vn.aicf.mobile.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.UserRepository;

/**
 * Tạo TÀI KHOẢN BAN ĐẦU để chủ quán vào app ngay:
 * <pre>
 *   chu      / chu123       - ADMIN    (chủ quán)         chỉ tạo khi bảng users còn trống
 *   quanly   / quanly123    - MANAGER  (quản lý)           *   nhanvien / nhanvien123  - CASHIER  (thu ngân)          |  tài khoản MẪU: thiếu tên nào thì tạo tên đó
 *   phache   / phache123    - BARISTA  (pha chế)           |  (CSDL cũ chạy trước V4 cũng có đủ 6 vai trò để demo)
 *   phucvu   / phucvu123    - WAITER   (phục vụ)           |
 *   giaohang / giaohang123  - DELIVERY (giao hàng)        /
 * </pre>
 * Không đặt trong file SQL dữ liệu mẫu vì mật khẩu phải được băm BCrypt bằng Java.
 * APP_SEED_DEMO=false: không tạo tài khoản mẫu (chủ quán tự tạo tài khoản cho nhân viên trong app).
 * Nhớ đổi mật khẩu khi dùng thật! (Danh mục, món, bàn mẫu nằm trong db/migration/afterMigrate__du_lieu_mau.sql.)
 */
@Slf4j
@Component
public class DataSeeder implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public DataSeeder(UserRepository users, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() == 0) {
            create("chu", "chu123", "Chủ quán", Role.ADMIN);
            log.info("Đã tạo tài khoản chủ quán: chu/chu123 - hãy đổi mật khẩu ngay");
        }
        if (props.seedDemoUsers()) {
            create("quanly", "quanly123", "Quản lý ca", Role.MANAGER);
            create("nhanvien", "nhanvien123", "Nhân viên bán hàng", Role.CASHIER);
            create("phache", "phache123", "Nhân viên pha chế", Role.BARISTA);
            create("phucvu", "phucvu123", "Nhân viên phục vụ", Role.WAITER);
            create("giaohang", "giaohang123", "Nhân viên giao hàng", Role.DELIVERY);
        }
    }

    /** Tạo tài khoản nếu tên đăng nhập chưa có (chạy lại nhiều lần không tạo trùng). */
    private void create(String username, String password, String fullName, Role role) {
        if (users.existsByUsername(username)) {
            return;
        }
        log.info("Tạo tài khoản mẫu {} ({})", username, role.label());
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setFullName(fullName);
        u.setRole(role);
        users.save(u);
    }
}
