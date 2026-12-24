package bfc.bfc.controller;

import bfc.bfc.dto.LoginResponse;
import bfc.bfc.dto.UpdateProfileRequest;
import bfc.bfc.entities.User;
import bfc.bfc.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long expirationMs;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PutMapping("/me")
    public ResponseEntity<?> updateProfile(@AuthenticationPrincipal User user,
                                           @Valid @RequestBody UpdateProfileRequest request,
                                           HttpServletResponse response) {
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Authentication required"));
        }
        try {
            LoginResponse loginResponse = userService.updateProfile(user, request);

            // Refresh cookie with new token (email may have changed)
            String token = loginResponse.getToken();
            if (token != null) {
                String sameSiteHeader = "bfc_token=" + token +
                        "; Path=/" +
                        "; Max-Age=" + (expirationMs / 1000) +
                        "; HttpOnly" +
                        (cookieSecure ? "; Secure" : "") +
                        "; SameSite=" + cookieSameSite;
                response.setHeader("Set-Cookie", sameSiteHeader);
                loginResponse.setToken(null);
            }

            return ResponseEntity.ok(loginResponse);
        } catch (RuntimeException e) {
            String message = e.getMessage() != null ? e.getMessage() : "Could not update credentials";
            return ResponseEntity.badRequest().body(Map.of("message", message));
        }
    }
}