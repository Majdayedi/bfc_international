package bfc.bfc.service;

import bfc.bfc.entities.RecoveryToken;
import bfc.bfc.entities.User;
import bfc.bfc.repository.RecoveryTokenRepository;
import bfc.bfc.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class RecoveryService {

    private final RecoveryTokenRepository recoveryTokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;

    public RecoveryService(RecoveryTokenRepository recoveryTokenRepository,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           MailService mailService) {
        this.recoveryTokenRepository = recoveryTokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
    }

    /** Always returns the same message; the token is only created if the email exists. */
    @Transactional
    public void requestReset(String email) {
        userRepository.findByEmail(email).ifPresent(user -> {
            String rawToken = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
            String tokenHash = TotpService.sha256Hex(rawToken);
            RecoveryToken token = RecoveryToken.builder()
                    .email(user.getEmail())
                    .tokenHash(tokenHash)
                    .expiresAt(Instant.now().plusSeconds(30 * 60))
                    .used(false)
                    .build();
            recoveryTokenRepository.save(token);
            // A mail problem must not change the response (account existence stays hidden).
            mailService.sendPasswordResetEmail(user.getEmail(), rawToken);
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Token is required");
        }
        String tokenHash = TotpService.sha256Hex(token);
        RecoveryToken recoveryToken = recoveryTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token"));
        if (recoveryToken.isUsed() || recoveryToken.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Invalid or expired token");
        }
        User user = userRepository.findByEmail(recoveryToken.getEmail())
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token"));
        if (newPassword == null || newPassword.length() < 15) {
            throw new IllegalArgumentException("New password must be at least 15 characters");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        // Invalidate all tokens for this user (old JWTs stop working).
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        recoveryToken.setUsed(true);
        recoveryTokenRepository.save(recoveryToken);
    }
}
