package bfc.bfc.service;

import bfc.bfc.config.TotpSecretEncryptor;
import bfc.bfc.entities.TotpPending;
import bfc.bfc.entities.TotpUsedCode;
import bfc.bfc.entities.User;
import bfc.bfc.repository.TotpPendingRepository;
import bfc.bfc.repository.TotpUsedCodeRepository;
import bfc.bfc.repository.UserRepository;
import bfc.bfc.util.TotpUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TotpServiceTest {

    private static final String TEST_KEY = "UZX+5i0LE59uk6EnIsxH7bZqS0v5OadLg6ZDlm+JXuY=";

    @Mock
    private TotpPendingRepository totpPendingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TotpUsedCodeRepository totpUsedCodeRepository;

    private TotpSecretEncryptor encryptor;
    private TotpService totpService;

    @BeforeEach
    void setUp() {
        encryptor = new TotpSecretEncryptor(TEST_KEY);
        totpService = new TotpService(totpPendingRepository, userRepository, totpUsedCodeRepository, encryptor);
    }

    private User user(String email) {
        return User.builder()
                .id(1L)
                .name("Test")
                .email(email)
                .password("x")
                .totpEnabled(false)
                .build();
    }

    @Test
    void wrongSetupCodeIsRejectedAndCounted() {
        String email = "a@bfc.com";
        TotpPending pending = TotpPending.builder()
                .email(email)
                .secret(TotpUtil.generateSecret())
                .expiresAt(Instant.now().plusSeconds(300))
                .failedAttempts(0)
                .build();
        when(totpPendingRepository.findByEmail(email)).thenReturn(Optional.of(pending));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> totpService.completeSetup(email, "000000"));
        assertEquals("Invalid code", ex.getMessage());
        assertEquals(1, pending.getFailedAttempts());
    }

    @Test
    void correctSetupCodeEnables2faAndReturnsBackupCodes() {
        String email = "a@bfc.com";
        User u = user(email);
        String secret = TotpUtil.generateSecret();
        String code = TotpUtil.generateCode(secret, Instant.now());
        TotpPending pending = TotpPending.builder()
                .email(email)
                .secret(secret)
                .expiresAt(Instant.now().plusSeconds(300))
                .failedAttempts(0)
                .build();
        when(totpPendingRepository.findByEmail(email)).thenReturn(Optional.of(pending));
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(u));

        List<String> backupCodes = totpService.completeSetup(email, code);

        assertEquals(10, backupCodes.size());
        assertTrue(u.isTotpEnabled());
        assertEquals(secret, encryptor.decrypt(u.getTotpSecret()));
        assertNotNull(u.getTotpBackupCodes());
        assertTrue(u.getTotpBackupCodes().contains(TotpService.sha256Hex(backupCodes.get(0))));
        verify(totpPendingRepository).deleteByEmail(email);
    }

    @Test
    void expiredSetupIsRejected() {
        String email = "a@bfc.com";
        TotpPending pending = TotpPending.builder()
                .email(email)
                .secret(TotpUtil.generateSecret())
                .expiresAt(Instant.now().minusSeconds(1))
                .failedAttempts(0)
                .build();
        when(totpPendingRepository.findByEmail(email)).thenReturn(Optional.of(pending));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> totpService.completeSetup(email, "123456"));
        assertEquals("2FA setup expired", ex.getMessage());
    }

    @Test
    void wrongLoginCodeIsRejectedAndCounted() {
        String email = "a@bfc.com";
        User u = user(email);
        u.setTotpEnabled(true);
        u.setTotpSecret(encryptor.encrypt(TotpUtil.generateSecret()));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> totpService.verifyLoginCode(u, "000000"));
        assertEquals("Invalid 2FA code", ex.getMessage());
        assertEquals(1, u.getTotpFailedAttempts());
    }

    @Test
    void correctLoginCodeWorksAndCodeCannotBeReused() {
        String email = "a@bfc.com";
        User u = user(email);
        u.setTotpEnabled(true);
        String secret = TotpUtil.generateSecret();
        u.setTotpSecret(encryptor.encrypt(secret));

        String code = TotpUtil.generateCode(secret, Instant.now());
        when(totpUsedCodeRepository.findByUserIdAndCode(1L, code))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(TotpUsedCode.builder().userId(1L).code(code).build()));
        totpService.verifyLoginCode(u, code);
        assertEquals(0, u.getTotpFailedAttempts());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> totpService.verifyLoginCode(u, code));
        assertEquals("Code already used", ex.getMessage());
    }
}
