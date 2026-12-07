package vn.aicf.mobile;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TimeZone;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableAsync
public class MobileBackendApplication {

    public static void main(String[] args) throws IOException {
        // Toàn hệ thống dùng giờ Việt Nam (thống kê "hôm nay" mới đúng khi chạy trên máy chủ giờ UTC)
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));

        // SQLite tự tạo FILE .db nhưng KHÔNG tự tạo THƯ MỤC chứa nó -> tạo trước khi Spring mở kết nối
        String dataDir = System.getenv().getOrDefault("APP_DATA_DIR", "./data");
        Files.createDirectories(Path.of(dataDir));

        SpringApplication.run(MobileBackendApplication.class, args);
    }
}
