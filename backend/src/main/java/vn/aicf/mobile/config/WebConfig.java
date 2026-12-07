package vn.aicf.mobile.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.time.Duration;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties props;

    public WebConfig(AppProperties props) {
        this.props = props;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Ảnh món tải từ máy lên: tên file không bao giờ trùng (ProductService.uploadImage) nên cho lưu đệm lâu.
        // Vị trí thư mục phải kết thúc bằng "/", không thì Spring bỏ mất phần "uploads" khi ghép đường dẫn.
        String uploads = Path.of(props.dataDir(), "uploads").toAbsolutePath().normalize().toUri().toString();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploads.endsWith("/") ? uploads : uploads + "/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic());
    }

    // Giao diện là app Android native, máy chủ chỉ có REST API: mở địa chỉ gốc thì chuyển sang trang tài liệu API
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/", "/swagger-ui.html");
    }
}
