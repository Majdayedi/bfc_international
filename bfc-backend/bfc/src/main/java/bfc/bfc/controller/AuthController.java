package bfc.bfc.controller;

import bfc.bfc.dto.LoginRequest;
import bfc.bfc.dto.LoginResponse;
import bfc.bfc.service.UserService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long expirationMs;

    public AuthController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request,
                                  HttpServletRequest httpRequest,
                                  HttpServletResponse response) {
        try {
            LoginResponse loginResponse = userService.login(request);

            // Set JWT as HttpOnly cookie
            String token = loginResponse.getToken();
            // SameSite attribute (Servlet Cookie has no setter before 6)
            String sameSiteHeader = "bfc_token=" + token +
                    "; Path=/" +
                    "; Max-Age=" + (expirationMs / 1000) +
                    "; HttpOnly" +
                    (cookieSecure ? "; Secure" : "") +
                    "; SameSite=" + cookieSameSite;
            response.setHeader("Set-Cookie", sameSiteHeader);

            // Do not leak token in JSON body
            loginResponse.setToken(null);

            return ResponseEntity.ok(loginResponse);
        } catch (RuntimeException e) {
            return ResponseEntity.status(401).body(
                Map.of("message", e.getMessage())
            );
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletResponse response) {
        // Clear cookie
        String clear = "bfc_token=; Path=/; Max-Age=0; HttpOnly" +
                (cookieSecure ? "; Secure" : "") +
                "; SameSite=" + cookieSameSite;
        response.setHeader("Set-Cookie", clear);
        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    // Endpoint to fetch CSRF token (Spring Security sets the cookie automatically)
    @GetMapping("/csrf")
    public ResponseEntity<?> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok(Map.of("token", csrfToken.getToken()));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(org.springframework.security.core.Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).body(Map.of("message", "Not authenticated"));
        }
        Object principal = authentication.getPrincipal();
        String name = "";
        String email = "";
        if (principal instanceof bfc.bfc.entities.User u) {
            name = u.getName();
            email = u.getEmail();
        } else {
            email = String.valueOf(principal);
        }
        return ResponseEntity.ok(Map.of("name", name, "email", email));
    }
}