package bfc.bfc.controller;

import bfc.bfc.config.QrCodeService;
import bfc.bfc.dto.ForgotPasswordRequest;
import bfc.bfc.dto.LoginRequest;
import bfc.bfc.dto.LoginResponse;
import bfc.bfc.dto.ResetPasswordRequest;
import bfc.bfc.dto.TotpSetupRequest;
import bfc.bfc.entities.TotpPending;
import bfc.bfc.entities.User;
import bfc.bfc.service.RecoveryService;
import bfc.bfc.service.TotpService;
import bfc.bfc.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {


    private final UserService userService;
    private final TotpService totpService;
    private final QrCodeService qrCodeService;
    private final RecoveryService recoveryService;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${app.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Value("${app.jwt.expiration-ms:86400000}")
    private long expirationMs;

    public AuthController(UserService userService,
                          TotpService totpService,
                          QrCodeService qrCodeService,
                          RecoveryService recoveryService) {
        this.userService = userService;
        this.totpService = totpService;
        this.qrCodeService = qrCodeService;
        this.recoveryService = recoveryService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request,
                                  HttpServletRequest httpRequest,
                                  HttpServletResponse response) {
        try {
            User user = userService.authenticate(request.getEmail(), request.getPassword());

            // Every dashboard user needs 2FA. First login: password only,
            // then a 2FA setup (QR + code) before 2FA is enabled.
            if (!user.isTotpEnabled()) {
                TotpPending pending = totpService.beginSetup(user);
                return ResponseEntity.ok(setupBody(pending, false));
            }

            // 2FA enabled: the code is required for every login.
            // Without a code, tell the frontend to show the 2FA code step.
            String code = request.getTotpCode();
            if (code == null || code.isBlank()) {
                Map<String, Object> body = new LinkedHashMap<>();
                body.put("totpCodeRequired", true);
                body.put("email", user.getEmail());
                return ResponseEntity.ok(body);
            }
            String trimmedCode = code.trim();
            if (trimmedCode.matches("\\d{6}")) {
                // 6 digits: code from the authenticator app.
                totpService.verifyLoginCode(user, trimmedCode);
            } else {
                // Backup code: use it, then show a new QR so the user can
                // connect the authenticator again. Login happens after setup.
                totpService.verifyBackupCode(user, trimmedCode);
                TotpPending pending = totpService.resetSetup(user);
                return ResponseEntity.ok(setupBody(pending, true));
            }

            LoginResponse loginResponse = userService.login(request);
            setAuthCookie(response, loginResponse.getToken());

            // Do not leak token in JSON body
            loginResponse.setToken(null);

            return ResponseEntity.ok(loginResponse);
        } catch (RuntimeException e) {
            return ResponseEntity.status(401).body(
                Map.of("message", e.getMessage())
            );
        }
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        try {
            recoveryService.requestReset(request.getEmail());
            // Same response whether or not the email exists.
            return ResponseEntity.ok(Map.of("message", "If the email exists, a reset link has been sent."));
        } catch (RuntimeException e) {
            return ResponseEntity.status(500).body(Map.of("message", "Something went wrong"));
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        try {
            recoveryService.resetPassword(request.getToken(), request.getNewPassword());
            return ResponseEntity.ok(Map.of("message", "Password reset. Please log in with the new password."));
        } catch (RuntimeException e) {
            return ResponseEntity.status(400).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/totp/setup")
    public ResponseEntity<?> totpSetup(@Valid @RequestBody TotpSetupRequest request,
                                       HttpServletResponse response) {
        try {
            var backupCodes = totpService.completeSetup(request.getEmail(), request.getCode().trim());
            // The user has a valid password and a confirmed new 2FA code:
            // sign in directly.
            LoginResponse loginResponse = userService.issueToken(request.getEmail());
            setAuthCookie(response, loginResponse.getToken());
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("message", "2FA enabled");
            body.put("backupCodes", backupCodes);
            body.put("name", loginResponse.getName());
            body.put("email", loginResponse.getEmail());
            body.put("role", loginResponse.getRole());
            return ResponseEntity.ok(body);
        } catch (RuntimeException e) {
            return ResponseEntity.status(400).body(Map.of("message", e.getMessage()));
        }
    }

    /** Build the 2FA setup response with a QR code for the pending secret. */
    private Map<String, Object> setupBody(TotpPending pending, boolean recovery) {
        String email = pending.getEmail();
        String label = java.net.URLEncoder.encode("BFC:" + email, java.nio.charset.StandardCharsets.UTF_8);
        String otpAuthUri = "otpauth://totp/" + label
                + "?secret=" + pending.getSecret()
                + "&issuer=BFC&algorithm=SHA1&digits=6&period=30";
        String qrCode;
        try {
            qrCode = qrCodeService.toDataUri(otpAuthUri);
        } catch (Exception e) {
            qrCode = null;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("totpRequired", true);
        if (recovery) {
            body.put("recovery", true);
        }
        if (qrCode != null) {
            body.put("qrCode", qrCode);
        }
        return body;
    }

    /** Set the JWT as an HttpOnly cookie. */
    private void setAuthCookie(HttpServletResponse response, String token) {
        // SameSite attribute (Servlet Cookie has no setter before 6)
        String sameSiteHeader = "bfc_token=" + token +
                "; Path=/" +
                "; Max-Age=" + (expirationMs / 1000) +
                "; HttpOnly" +
                (cookieSecure ? "; Secure" : "") +
                "; SameSite=" + cookieSameSite;
        response.setHeader("Set-Cookie", sameSiteHeader);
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
        String role = "USER";
        if (principal instanceof User u) {
            name = u.getName();
            email = u.getEmail();
            role = (u.getRole() != null ? u.getRole() : bfc.bfc.entities.UserRole.USER).name();
        } else {
            email = String.valueOf(principal);
        }
        return ResponseEntity.ok(Map.of("name", name, "email", email, "role", role));
    }
}
