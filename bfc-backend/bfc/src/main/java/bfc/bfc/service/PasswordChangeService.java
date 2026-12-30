package bfc.bfc.service;

import bfc.bfc.entities.PendingPasswordChange;
import bfc.bfc.entities.User;
import bfc.bfc.repository.PendingPasswordChangeRepository;
import bfc.bfc.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;

/** Changes the password in two steps: request + email code, then confirm. */
@Service
public class PasswordChangeService {

    private static final int CODE_TTL_SECONDS = 15 * 60;
    private static final int MAX_ATTEMPTS = 5;

    private final PendingPasswordChangeRepository pendingRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailService mailService;
    private final SecureRandom random = new SecureRandom();

    public PasswordChangeService(PendingPasswordChangeRepository pendingRepository,
                                 UserRepository userRepository,
                                 PasswordEncoder passwordEncoder,
                                 MailService mailService) {
        this.pendingRepository = pendingRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
    }

    /** Stores the new password (hashed) and emails a 6-digit code. The password is not changed yet. */
    @Transactional
    public void requestChange(Long userId, String newPassword) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String code = newCode();
        PendingPasswordChange pending = pendingRepository.findByUserId(userId)
                .orElseGet(PendingPasswordChange::new);
        pending.setUserId(userId);
        pending.setNewPasswordHash(passwordEncoder.encode(newPassword));
        pending.setCodeHash(TotpService.sha256Hex(code));
        pending.setExpiresAt(Instant.now().plusSeconds(CODE_TTL_SECONDS));
        pending.setAttempts(0);
        pendingRepository.save(pending);

        boolean sent = mailService.sendPasswordChangeCode(user.getEmail(), code);
        if (!sent) {
            pendingRepository.delete(pending);
            throw new IllegalStateException("Could not send the confirmation code email. Try again later.");
        }
    }

    /** Sends a fresh confirmation code for the waiting password change. */
    @Transactional
    public void resendCode(Long userId) {
        PendingPasswordChange pending = pendingRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("No password change is waiting. Start again."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String code = newCode();
        pending.setCodeHash(TotpService.sha256Hex(code));
        pending.setExpiresAt(Instant.now().plusSeconds(CODE_TTL_SECONDS));
        pending.setAttempts(0);
        pendingRepository.save(pending);

        boolean sent = mailService.sendPasswordChangeCode(user.getEmail(), code);
        if (!sent) {
            throw new IllegalStateException("Could not send the confirmation code email. Try again later.");
        }
    }

    private String newCode() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    /** Applies the pending password change when the code is correct. */
    @Transactional
    public void confirmChange(Long userId, String code) {
        PendingPasswordChange pending = pendingRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("No password change is waiting"));
        if (pending.getExpiresAt().isBefore(Instant.now())) {
            pendingRepository.delete(pending);
            throw new IllegalArgumentException("Confirmation code expired. Start again.");
        }
        if (pending.getAttempts() >= MAX_ATTEMPTS) {
            pendingRepository.delete(pending);
            throw new IllegalArgumentException("Too many wrong codes. Start again.");
        }
        if (code == null || !TotpService.sha256Hex(code.trim()).equals(pending.getCodeHash())) {
            pending.setAttempts(pending.getAttempts() + 1);
            pendingRepository.save(pending);
            throw new IllegalArgumentException("Wrong confirmation code");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setPassword(pending.getNewPasswordHash());
        // Invalidate all old sessions; the user logs in again with the new password.
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        pendingRepository.delete(pending);
    }
}
