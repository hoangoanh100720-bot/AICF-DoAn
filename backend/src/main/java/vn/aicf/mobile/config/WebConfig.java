package vn.aicf.mobile.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;

@Slf4j
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties props;

    public WebConfig(AppProperties props) {
        this.props = props;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String dir = props.frontendDir();
        if (dir == null || dir.isBlank() || !Files.isDirectory(Path.of(dir))) {
            log.info("Không phục vụ giao diện PWA (không thấy thư mục '{}'). Chỉ chạy REST API.", dir);
            return;
        }
        String location = Path.of(dir).toAbsolutePath().normalize().toUri().toString();
        log.info("Phục vụ giao diện PWA từ {}", location);
        registry.addResourceHandler("/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.noCache());
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }
}
