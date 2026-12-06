package vn.aicf.mobile.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.aicf.mobile.domain.Perm;
import vn.aicf.mobile.repository.UserRepository;
import vn.aicf.mobile.service.PermissionService;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * BỘ LỌC chạy trước mọi request: đọc header "Authorization: Bearer ...", kiểm tra JWT
 * rồi báo cho Spring Security biết ai đang gọi, vai trò gì ("ROLE_ADMIN", "ROLE_CASHIER"...)
 * và có những quyền nào ("PERM_PAYMENT", "PERM_STATS_VIEW"... - tick ở màn Phân quyền).
 *
 * <p>Nạp lại người dùng từ CSDL ở mỗi request để: tài khoản bị khóa / đổi vai trò / bị bỏ tick quyền có hiệu lực NGAY,
 * không phải chờ token hết hạn. Token sai hoặc không có -> request đi tiếp dưới dạng "khách vãng lai";
 * API nào cần đăng nhập sẽ bị SecurityConfig chặn với mã 401.
 *
 * <p>Không gắn @Component để Spring Boot không tự đăng ký thêm 1 lần nữa vào chuỗi filter của servlet
 * (filter được thêm thủ công trong {@link SecurityConfig}).
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final PermissionService permissions;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepository, PermissionService permissions) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.permissions = permissions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            jwtService.parse(header.substring(7).trim())
                    .flatMap(userRepository::findById)
                    .filter(u -> u.isActive())
                    .ifPresent(u -> {
                        // Quyền theo vai trò (đọc từ bộ nhớ đệm của PermissionService, không tốn thêm truy vấn)
                        Set<Perm> perms = permissions.of(u.getRole());
                        AuthUser principal = AuthUser.of(u, perms);
                        // Danh sách "thẻ" cho Spring Security: ROLE_CASHIER + PERM_ORDER, PERM_PAYMENT...
                        // -> SecurityConfig dùng hasRole('ADMIN') / hasAuthority('PERM_PAYMENT'),
                        //    controller dùng @PreAuthorize("hasAuthority('PERM_SHIFT_OPEN')")
                        List<SimpleGrantedAuthority> authorities = new ArrayList<>();
                        authorities.add(new SimpleGrantedAuthority("ROLE_" + u.getRole().name()));
                        perms.forEach(p -> authorities.add(new SimpleGrantedAuthority(p.authority())));
                        SecurityContextHolder.getContext().setAuthentication(
                                new UsernamePasswordAuthenticationToken(principal, null, authorities));
                    });
        }
        chain.doFilter(request, response);
    }
}
