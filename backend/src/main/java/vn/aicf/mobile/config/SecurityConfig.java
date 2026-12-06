package vn.aicf.mobile.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import vn.aicf.mobile.common.ApiError;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.PermissionService;

import java.io.IOException;
import java.util.List;

/**
 * CẤU HÌNH BẢO MẬT - toàn bộ luật "ai được gọi API nào" nằm ở MỘT chỗ để dễ đọc / dễ chấm.
 *
 * <p>Từ V4 luật dựa trên QUYỀN (tick ở màn Phân quyền), không cứng theo vai trò: JwtAuthFilter gắn cho người gọi
 * "PERM_xxx" theo vai trò của họ, ở đây chỉ hỏi hasAuthority("PERM_xxx"). Chủ quán (ADMIN) luôn có mọi quyền.
 * <pre>
 *   API                                               Cần gì
 *   ------------------------------------------------  ---------------------------------------------
 *   /api/auth/** (đăng nhập), GET /api/shop, /api/health  Mọi người (màn đăng nhập cần tên quán)
 *   GET /api/categories, /products, /product-options, /tables, /ingredients   Đã đăng nhập
 *   POST/PUT/DELETE categories, products, product-options, tables   PERM_MENU_MANAGE
 *   POST/PUT/DELETE ingredients, PUT công thức món    PERM_INVENTORY_MANAGE
 *   /api/stats/**                                     PERM_STATS_VIEW
 *   /api/chat/** (hỏi Trợ lý AI, lịch sử chat)        PERM_AI_CHAT
 *   /api/settings/** (quán, ngân hàng, SePay, AI)     PERM_SETTINGS
 *   /api/permissions/**                               ROLE_ADMIN (chỉ chủ quán sửa được bảng quyền)
 *   /api/users/me/**                                  Đã đăng nhập
 *   /api/users/** còn lại                             PERM_USER_MANAGE (chi tiết thêm trong UserService)
 *   Các /api/** còn lại (đơn, ca két, chấm công...)   Đã đăng nhập + @PreAuthorize / luật trong Service
 *   Đường dẫn ngoài /api (giao diện PWA, Swagger)     Mọi người
 * </pre>
 * App chỉ dùng nội bộ quán: không có API nào cho khách hàng.
 */
@Configuration
@EnableMethodSecurity   // bật @PreAuthorize("hasAuthority('PERM_PAYMENT')") trên từng phương thức controller
public class SecurityConfig {

    /** Băm mật khẩu bằng BCrypt (có "muối" ngẫu nhiên, chậm có chủ đích -> khó dò mật khẩu). */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService, UserRepository users,
                                           PermissionService permissions, ObjectMapper json) throws Exception {
        http
                // API dùng JWT trong header, không dùng cookie phiên -> tắt CSRF và không tạo session
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(c -> { })   // dùng bean corsConfigurationSource bên dưới
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        // Trình duyệt gửi OPTIONS trước request khác nguồn (CORS preflight)
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/**", "/api/health", "/api/shop").permitAll()
                        // SePay gọi tới không có JWT: SePayService tự kiểm tra khóa webhook (Authorization: Apikey ...)
                        .requestMatchers(HttpMethod.POST, "/api/payments/sepay/webhook").permitAll()
                        // Công thức món nằm dưới /api/products nhưng thuộc việc KHO -> khai báo TRƯỚC luật thực đơn
                        // (Spring xét luật từ trên xuống, gặp luật khớp đầu tiên thì dừng)
                        .requestMatchers(HttpMethod.PUT, "/api/products/*/recipe").hasAuthority("PERM_INVENTORY_MANAGE")
                        .requestMatchers(HttpMethod.GET, "/api/categories/**", "/api/products/**", "/api/product-options/**",
                                "/api/tables/**", "/api/ingredients/**").authenticated()
                        .requestMatchers("/api/categories/**", "/api/products/**", "/api/product-options/**",
                                "/api/tables/**").hasAuthority("PERM_MENU_MANAGE")
                        .requestMatchers("/api/ingredients/**").hasAuthority("PERM_INVENTORY_MANAGE")
                        .requestMatchers("/api/users/me", "/api/users/me/**").authenticated()
                        .requestMatchers("/api/users/**").hasAuthority("PERM_USER_MANAGE")
                        .requestMatchers("/api/stats/**").hasAuthority("PERM_STATS_VIEW")
                        .requestMatchers("/api/chat", "/api/chat/**").hasAuthority("PERM_AI_CHAT")
                        .requestMatchers("/api/permissions/**").hasRole("ADMIN")
                        .requestMatchers("/api/settings/**").hasAuthority("PERM_SETTINGS")
                        .requestMatchers("/api/**").authenticated()
                        // Mọi đường dẫn ngoài /api: giao diện PWA, ảnh, và trang Swagger
                        // (/swagger-ui.html, /swagger-ui/**, /v3/api-docs) -> mở tự do. Trang Swagger chỉ là tài liệu;
                        // khi bấm "Try it out" gọi vào /api/** thì vẫn phải qua đúng các luật quyền ở trên.
                        .anyRequest().permitAll())
                // Trả lỗi 401 / 403 dạng JSON giống mọi lỗi khác (mặc định Spring trả trang HTML)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                writeError(res, json, 401, "Unauthorized", "Bạn cần đăng nhập (token thiếu, sai hoặc đã hết hạn)"))
                        .accessDeniedHandler((req, res, ex) ->
                                writeError(res, json, 403, "Forbidden", "Bạn không có quyền thực hiện thao tác này")))
                // Chèn bộ lọc JWT trước bộ lọc đăng nhập mặc định
                .addFilterBefore(new JwtAuthFilter(jwtService, users, permissions), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /**
     * CORS: cho phép app Capacitor (chạy ở http://localhost bên trong điện thoại) và các nguồn trong cấu hình
     * gọi API khác nguồn. PWA do chính backend phục vụ thì cùng nguồn, không cần CORS.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(props.corsOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }

    private static void writeError(HttpServletResponse res, ObjectMapper json, int status, String error, String message)
            throws IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        json.writeValue(res.getOutputStream(), ApiError.of(status, error, message));
    }
}
