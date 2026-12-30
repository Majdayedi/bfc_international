package bfc.bfc.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    // Nullable so existing rows can be backfilled on startup (see DataSeeder).
    @Enumerated(EnumType.STRING)
    @Column(name = "role")
    private UserRole role;

    @Column(name = "notifications_seen_at")
    private Instant notificationsSeenAt;

    // Two-factor authentication (TOTP)
    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled = false;

    // Encrypted TOTP secret (base32). Null until 2FA is enabled.
    @Column(name = "totp_secret")
    private String totpSecret;

    // Comma-separated SHA-256 hashes of the one-time backup codes.
    @Column(name = "totp_backup_codes", length = 2000)
    private String totpBackupCodes;

    // Consecutive wrong 2FA codes at login. Reset to 0 on a correct code.
    @Column(name = "totp_failed_attempts", nullable = false)
    private int totpFailedAttempts = 0;

    // Bumped on password reset so old JWTs stop working.
    @Column(name = "token_version", nullable = false)
    private long tokenVersion = 0;
}
