package bfc.bfc.service;

import bfc.bfc.config.TotpSecretEncryptor;
import bfc.bfc.entities.TotpPending;
import bfc.bfc.entities.TotpUsedCode;
import bfc.bfc.entities.User;
import bfc.bfc.repository.TotpPendingRepository;
import bfc.bfc.repository.TotpUsedCodeRepository;
import bfc.bfc.repository.UserRepository;
import bfc.bfc.util.TotpUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class TotpService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int BACKUP_CODE_COUNT = 10;
    private static final int BACKUP_CODE_LENGTH = 8;

    private final TotpPendingRepository totpPendingRepository;
    private final UserRepository userRepository;
    private final TotpUsedCodeRepository totpUsedCodeRepository;
    private final TotpSecretEncryptor stringEncryptor;

    public TotpService(TotpPendingRepository totpPendingRepository,
                       UserRepository userRepository,
                       TotpUsedCodeRepository totpUsedCodeRepository,
                       TotpSecretEncryptor stringEncryptor) {
        this.totpPendingRepository = totpPendingRepository;
        this.userRepository = userRepository;
        this.totpUsedCodeRepository = totpUsedCodeRepository;
        this.stringEncryptor = stringEncryptor;
    }

    /**
     * Start the 2FA setup for a user that has a valid password but no 2FA yet.
     * The pending state expires after 5 minutes.
     */
    @Transactional
    public TotpPending beginSetup(User user) {
        Instant now = Instant.now();
        TotpPending pending = totpPendingRepository.findByEmail(user.getEmail()).orElse(null);
        if (pending == null) {
            pending = TotpPending.builder()
                    .email(user.getEmail())
                    .secret(TotpUtil.generateSecret())
                    .expiresAt(now.plusSeconds(5 * 60))
                    .failedAttempts(0)
                    .build();
        } else if (pending.getExpiresAt().isBefore(now)) {
            // Expired: reuse the row (email is unique) with a fresh secret.
            pending.setSecret(TotpUtil.generateSecret());
            pending.setExpiresAt(now.plusSeconds(5 * 60));
            pending.setFailedAttempts(0);
        }
        totpPendingRepository.save(pending);
        return pending;
    }

    /**
     * Admin action: clear a user's 2FA so the user gets a new QR code at the
     * next login. Old sessions are ended so the user must log in again.
     */
    @Transactional
    public void resetForUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        user.setTotpBackupCodes(null);
        user.setTotpFailedAttempts(0);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        totpPendingRepository.deleteByEmail(user.getEmail());
    }

    /**
     * Start a fresh 2FA setup with a new secret, e.g. after a backup code was
     * used because the user lost the authenticator.
     */
    @Transactional
    public TotpPending resetSetup(User user) {
        Instant now = Instant.now();
        TotpPending pending = totpPendingRepository.findByEmail(user.getEmail())
                .orElseGet(() -> TotpPending.builder().email(user.getEmail()).build());
        pending.setSecret(TotpUtil.generateSecret());
        pending.setExpiresAt(now.plusSeconds(5 * 60));
        pending.setFailedAttempts(0);
        totpPendingRepository.save(pending);
        return pending;
    }

    /** Confirm the 6-digit code from the authenticator app. Enables 2FA. */
    @Transactional
    public List<String> completeSetup(String email, String code) {
        TotpPending pending = totpPendingRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("2FA setup not found"));
        if (pending.getExpiresAt().isBefore(Instant.now())) {
            totpPendingRepository.deleteByEmail(email);
            throw new IllegalStateException("2FA setup expired");
        }
        if (!TotpUtil.isValidCode(pending.getSecret(), code, Instant.now())) {
            pending.setFailedAttempts(pending.getFailedAttempts() + 1);
            if (pending.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
                totpPendingRepository.deleteByEmail(email);
                throw new IllegalArgumentException("Too many wrong codes. Please start again.");
            }
            totpPendingRepository.save(pending);
            throw new IllegalArgumentException("Invalid code");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("User not found"));
        user.setTotpEnabled(true);
        user.setTotpSecret(stringEncryptor.encrypt(pending.getSecret()));
        List<String> backupCodes = generateBackupCodes();
        user.setTotpBackupCodes(hashBackupCodes(backupCodes));
        user.setTotpFailedAttempts(0);
        userRepository.save(user);

        // Block reuse of the setup code too.
        markCodeUsed(user, code);

        totpPendingRepository.deleteByEmail(email);

        // Backup codes are shown once, at setup.
        return backupCodes;
    }

    /**
     * Verify the 6-digit code for a login of an already enabled 2FA account.
     */
    @Transactional
    public void verifyLoginCode(User user, String code) {
        String secret = stringEncryptor.decrypt(user.getTotpSecret());
        if (!TotpUtil.isValidCode(secret, code, Instant.now())) {
            user.setTotpFailedAttempts(user.getTotpFailedAttempts() + 1);
            if (user.getTotpFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
                throw new IllegalArgumentException("Too many wrong codes. Please try again later.");
            }
            userRepository.save(user);
            throw new IllegalArgumentException("Invalid 2FA code");
        }
        if (isCodeUsed(user.getId(), code)) {
            throw new IllegalArgumentException("Code already used");
        }
        user.setTotpFailedAttempts(0);
        userRepository.save(user);
        markCodeUsed(user, code);
    }

    /**
     * Verify a one-time backup code for an already enabled 2FA account.
     * A valid backup code is removed, so it cannot be used again.
     */
    @Transactional
    public void verifyBackupCode(User user, String code) {
        String normalized = normalizeBackupCode(code);
        String stored = user.getTotpBackupCodes();
        if (normalized.isEmpty() || stored == null || stored.isBlank()) {
            throw new IllegalArgumentException("Invalid backup code");
        }
        String hash = sha256Hex(normalized);
        List<String> hashes = new java.util.ArrayList<>(java.util.Arrays.asList(stored.split(",")));
        if (!hashes.remove(hash)) {
            user.setTotpFailedAttempts(user.getTotpFailedAttempts() + 1);
            if (user.getTotpFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
                throw new IllegalArgumentException("Too many wrong codes. Please try again later.");
            }
            userRepository.save(user);
            throw new IllegalArgumentException("Invalid backup code");
        }
        user.setTotpBackupCodes(String.join(",", hashes));
        user.setTotpFailedAttempts(0);
        userRepository.save(user);
    }

    /** Backup codes are 8 letters/digits. Accept lowercase and dashes. */
    static String normalizeBackupCode(String code) {
        if (code == null) {
            return "";
        }
        return code.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    private boolean isCodeUsed(Long userId, String code) {
        return totpUsedCodeRepository.findByUserIdAndCode(userId, code).isPresent();
    }

    private void markCodeUsed(User user, String code) {
        if (totpUsedCodeRepository.findByUserIdAndCode(user.getId(), code).isEmpty()) {
            totpUsedCodeRepository.save(TotpUsedCode.builder()
                    .userId(user.getId())
                    .code(code)
                    .build());
        }
    }

    private List<String> generateBackupCodes() {
        java.security.SecureRandom random = new java.security.SecureRandom();
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        List<String> codes = new java.util.ArrayList<>();
        for (int i = 0; i < BACKUP_CODE_COUNT; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < BACKUP_CODE_LENGTH; j++) {
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            codes.add(sb.toString());
        }
        return codes;
    }

    private String hashBackupCodes(List<String> codes) {
        StringBuilder sb = new StringBuilder();
        for (String code : codes) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(sha256Hex(code));
        }
        return sb.toString();
    }

    static String sha256Hex(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
