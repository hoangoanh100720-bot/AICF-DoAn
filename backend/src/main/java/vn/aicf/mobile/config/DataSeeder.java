package vn.aicf.mobile.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.aicf.mobile.domain.Role;
import vn.aicf.mobile.domain.User;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.PasswordVault;

@Slf4j
@Component
public class DataSeeder implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordVault vault;
    private final AppProperties props;

    public DataSeeder(UserRepository users, PasswordVault vault, AppProperties props) {
        this.users = users;
        this.vault = vault;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!props.seedDemoUsers()) {
            if (users.count() == 0) {
                log.info("Chưa có tài khoản nào: mở app, bấm \"Tạo tài khoản chủ quán\" ở màn Đăng nhập");
            }
            return;
        }
        // Tài khoản mẫu để trình diễn (APP_SEED_DEMO=true); quán chạy thật thì người đầu tiên tự đăng ký làm chủ quán
        if (!users.existsByRole(Role.ADMIN)) {
            create("chu", "chu123", "Chủ quán", Role.ADMIN);
        }
        create("quanly", "quanly123", "Quản lý ca", Role.MANAGER);
        create("nhanvien", "nhanvien123", "Nhân viên bán hàng", Role.CASHIER);
        create("phache", "phache123", "Nhân viên pha chế", Role.BARISTA);
        create("phucvu", "phucvu123", "Nhân viên phục vụ", Role.WAITER);
        create("giaohang", "giaohang123", "Nhân viên giao hàng", Role.DELIVERY);
    }

    private void create(String username, String password, String fullName, Role role) {
        if (users.existsByUsername(username)) {
            return;
        }
        log.info("Tạo tài khoản mẫu {} ({})", username, role.label());
        User u = new User();
        u.setUsername(username);
        vault.store(u, password);
        u.setFullName(fullName);
        u.setRole(role);
        users.save(u);
    }
}
