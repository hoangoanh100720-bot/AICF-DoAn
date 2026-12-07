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
                        Set<Perm> perms = permissions.of(u.getRole());
                        AuthUser principal = AuthUser.of(u, perms);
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
