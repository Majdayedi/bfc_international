package bfc.bfc.controller;

import bfc.bfc.dto.ConfirmPasswordChangeRequest;
import bfc.bfc.dto.CreateUserRequest;
import bfc.bfc.dto.LoginResponse;
import bfc.bfc.dto.UpdateProfileRequest;
import bfc.bfc.dto.UpdateUserRequest;
import bfc.bfc.dto.UserResponse;
import bfc.bfc.entities.User;
import bfc.bfc.service.PasswordChangeService;
import bfc.bfc.service.TotpService;
import bfc.bfc.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final PasswordChangeService passwordChangeService;
    private final TotpService totpService;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long expirationMs;

    public UserController(UserService userService, PasswordChangeService passwordChangeService,
                          TotpService totpService) {
        this.userService = userService;
        this.passwordChangeService = passwordChangeService;
        this.totpService = totpService;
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

            // A new password needs an email confirmation code before it is applied.
            boolean passwordChangePending = false;
            String newPassword = request.getNewPassword();
            if (newPassword != null && !newPassword.trim().isEmpty()) {
                passwordChangeService.requestChange(user.getId(), newPassword);
                passwordChangePending = true;
            }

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

            Map<String, Object> body = new java.util.LinkedHashMap<>();
            body.put("name", loginResponse.getName());
            body.put("email", loginResponse.getEmail());
            body.put("role", loginResponse.getRole());
            body.put("passwordChangePending", passwordChangePending);
            return ResponseEntity.ok(body);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not update credentials")));
        }
    }

    /** Apply a pending password change after the email code is entered. */
    @PostMapping("/me/password/confirm")
    public ResponseEntity<?> confirmPasswordChange(@AuthenticationPrincipal User user,
                                                   @Valid @RequestBody ConfirmPasswordChangeRequest request,
                                                   HttpServletResponse response) {
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Authentication required"));
        }
        try {
            passwordChangeService.confirmChange(user.getId(), request.getCode());
            // All sessions are invalid now; clear the cookie so the user logs in again.
            response.setHeader("Set-Cookie", "bfc_token=; Path=/; Max-Age=0; HttpOnly"
                    + (cookieSecure ? "; Secure" : "") + "; SameSite=" + cookieSameSite);
            return ResponseEntity.ok(Map.of("message", "Password changed. Please log in again."));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not change the password")));
        }
    }

    /** Send a new confirmation code for the waiting password change. */
    @PostMapping("/me/password/resend")
    public ResponseEntity<?> resendPasswordChangeCode(@AuthenticationPrincipal User user) {
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Authentication required"));
        }
        try {
            passwordChangeService.resendCode(user.getId());
            return ResponseEntity.ok(Map.of(
                    "message", "A new code was sent to " + user.getEmail(),
                    "email", user.getEmail()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not send the code")));
        }
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> listUsers() {
        return ResponseEntity.ok(userService.listUsers());
    }

    @PostMapping
    public ResponseEntity<?> createUser(@Valid @RequestBody CreateUserRequest request) {
        try {
            return ResponseEntity.status(201).body(userService.createUser(request));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not create user")));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateUser(@PathVariable Long id,
                                        @Valid @RequestBody UpdateUserRequest request,
                                        @AuthenticationPrincipal User actingUser) {
        try {
            return ResponseEntity.ok(userService.updateUser(id, request, actingUser));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not update user")));
        }
    }

    /** Admin action: reset a user's 2FA so a new QR code is shown at next login. */
    @PostMapping("/{id}/reset-2fa")
    public ResponseEntity<?> resetUser2fa(@PathVariable Long id) {
        try {
            totpService.resetForUser(id);
            return ResponseEntity.ok(Map.of("message", "2FA reset. The user will get a new QR code at the next login."));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not reset 2FA")));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable Long id,
                                        @AuthenticationPrincipal User actingUser) {
        try {
            userService.deleteUser(id, actingUser);
            return ResponseEntity.ok(Map.of("message", "User deleted successfully"));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(Map.of("message", message(e, "Could not delete user")));
        }
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(m -> m != null && !m.isBlank())
                .findFirst()
                .orElse("Invalid request");
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    private static String message(RuntimeException e, String fallback) {
        return e.getMessage() != null ? e.getMessage() : fallback;
    }
}
