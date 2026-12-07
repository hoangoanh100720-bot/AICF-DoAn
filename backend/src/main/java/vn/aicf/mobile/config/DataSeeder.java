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
