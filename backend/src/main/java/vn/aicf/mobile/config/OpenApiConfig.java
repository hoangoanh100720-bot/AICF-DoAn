package vn.aicf.mobile.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.customizers.OperationCustomizer;
import vn.aicf.mobile.common.CrudController;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI openApi() {
        String scheme = "bearer-jwt";
        return new OpenAPI()
                .info(new Info()
                        .title("AICF Coffee Mobile - REST API")
                        .version("1.0.0")
                        .description("REST API (Spring Boot) cho app bán hàng NỘI BỘ của quán cà phê - dành cho 6 vai trò "
                                + "(chủ quán ADMIN, quản lý, thu ngân, pha chế, phục vụ, giao hàng) với quyền tick theo vai trò, không có phần cho khách. "
                                + "Gồm: đăng nhập JWT / Google (Firebase), người dùng, thực đơn, sơ đồ bàn, gọi món - pha chế - thu tiền, "
                                + "thông báo FCM, Trợ lý AI, thống kê. Dữ liệu lưu trong SQLite. "
                                + "Thử: 01. Xác thực > POST /api/auth/login (nhanvien / nhanvien123) > chép token > bấm Authorize."))
                .addSecurityItem(new SecurityRequirement().addList(scheme))
                .components(new Components().addSecuritySchemes(scheme, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }

    @Bean
    public OperationCustomizer crudSummaries() {
        return (operation, handler) -> {
            Class<?> type = handler.getBeanType();
            Tag tag = type.getAnnotation(Tag.class);
            if (!CrudController.class.isAssignableFrom(type) || tag == null || operation.getSummary() == null) {
                return operation;
            }
            String resource = tag.name().replaceFirst("^\\d+\\.\\s*", "").toLowerCase();
            String s = operation.getSummary();
            int bracket = s.indexOf(" (");
            operation.setSummary(bracket < 0 ? s + " " + resource : s.substring(0, bracket) + " " + resource + s.substring(bracket));
            return operation;
        };
    }
}
