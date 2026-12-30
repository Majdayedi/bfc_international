package bfc.bfc.config;

import bfc.bfc.entities.User;
import bfc.bfc.entities.UserRole;
import bfc.bfc.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String token = null;

        // 1. HttpOnly cookie (preferred)
        if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if ("bfc_token".equals(c.getName())) {
                    token = c.getValue();
                    break;
                }
            }
        }

        // 2. Fallback to Authorization header (for backwards compatibility / dev tools)
        if (token == null) {
            String authHeader = request.getHeader("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                token = authHeader.substring(7);
            }
        }

        if (token != null && jwtService.isTokenValid(token)) {
            String email = jwtService.extractEmail(token);
            var userOpt = userRepository.findByEmail(email);
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                // Token version must match the user (bumped on password reset).
                try {
                    if (jwtService.extractTokenVersion(token) != user.getTokenVersion()) {
                        userOpt = java.util.Optional.empty();
                    }
                } catch (Exception ignored) {
                    userOpt = java.util.Optional.empty();
                }
            }
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                UserRole role = user.getRole() != null ? user.getRole() : UserRole.USER;
                var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
                var authToken = new UsernamePasswordAuthenticationToken(user, null, authorities);
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        }

        filterChain.doFilter(request, response);
    }
}
