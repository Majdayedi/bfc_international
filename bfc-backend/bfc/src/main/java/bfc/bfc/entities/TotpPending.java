package bfc.bfc.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "totp_pending")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TotpPending {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    // Base32 secret for the pending TOTP enrollment.
    @Column(nullable = false)
    private String secret;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts = 0;
}
