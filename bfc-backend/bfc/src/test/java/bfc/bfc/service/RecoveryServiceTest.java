package bfc.bfc.service;

import bfc.bfc.entities.RecoveryToken;
import bfc.bfc.entities.User;
import bfc.bfc.repository.RecoveryTokenRepository;
import bfc.bfc.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecoveryServiceTest {

    @Mock
    private RecoveryTokenRepository recoveryTokenRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private MailService mailService;

    private RecoveryService recoveryService;

    @BeforeEach
    void setUp() {
        recoveryService = new RecoveryService(recoveryTokenRepository, userRepository, passwordEncoder, mailService);
    }

    @Test
    void unknownEmailDoesNotCreateToken() {
        when(userRepository.findByEmail("nobody@bfc.com")).thenReturn(Optional.empty());
        recoveryService.requestReset("nobody@bfc.com");
        verifyNoInteractions(recoveryTokenRepository, mailService);
    }

    @Test
    void requestResetCreatesTokenAndSendsEmail() {
        User u = User.builder().id(1L).name("T").email("a@bfc.com").password("x").build();
        when(userRepository.findByEmail("a@bfc.com")).thenReturn(Optional.of(u));

        recoveryService.requestReset("a@bfc.com");

        verify(recoveryTokenRepository).save(any(RecoveryToken.class));
        verify(mailService).sendPasswordResetEmail(eq("a@bfc.com"), anyString());
    }

    @Test
    void resetPasswordWithWrongTokenFails() {
        String badHash = TotpService.sha256Hex("bad");
        when(recoveryTokenRepository.findByTokenHash(badHash)).thenReturn(Optional.empty());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> recoveryService.resetPassword("bad", "newpassword1234567890"));
        assertEquals("Invalid or expired token", ex.getMessage());
    }

    @Test
    void resetPasswordWorksAndTokenIsSingleUse() {
        RecoveryToken token = RecoveryToken.builder()
                .email("a@bfc.com")
                .tokenHash(TotpService.sha256Hex("tok"))
                .expiresAt(Instant.now().plusSeconds(600))
                .used(false)
                .build();
        User u = User.builder().id(1L).name("T").email("a@bfc.com").password("x").tokenVersion(0).build();
        when(recoveryTokenRepository.findByTokenHash(TotpService.sha256Hex("tok"))).thenReturn(Optional.of(token));
        when(userRepository.findByEmail("a@bfc.com")).thenReturn(Optional.of(u));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");

        recoveryService.resetPassword("tok", "newpassword1234567890");

        assertEquals("encoded", u.getPassword());
        assertEquals(1, u.getTokenVersion());
        assertTrue(token.isUsed());
    }

    @Test
    void resetPasswordTokenCannotBeReused() {
        RecoveryToken token = RecoveryToken.builder()
                .email("a@bfc.com")
                .tokenHash(TotpService.sha256Hex("tok"))
                .expiresAt(Instant.now().plusSeconds(600))
                .used(false)
                .build();
        when(recoveryTokenRepository.findByTokenHash(TotpService.sha256Hex("tok"))).thenReturn(Optional.of(token));
        token.setUsed(true);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> recoveryService.resetPassword("tok", "newpassword1234567890"));
        assertEquals("Invalid or expired token", ex.getMessage());
    }
}
