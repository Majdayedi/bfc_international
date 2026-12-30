package bfc.bfc.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class TotpUtilTest {

    private static final Instant NOW = Instant.ofEpochSecond(1_700_000_000L);

    @Test
    void correctCodeIsValid() {
        String secret = TotpUtil.generateSecret();
        String code = TotpUtil.generateCode(secret, NOW);
        assertTrue(TotpUtil.isValidCode(secret, code, NOW));
    }

    @Test
    void wrongCodeIsInvalid() {
        String secret = TotpUtil.generateSecret();
        String valid = TotpUtil.generateCode(secret, NOW);
        String wrong = "000000".equals(valid) ? "111111" : "000000";
        assertFalse(TotpUtil.isValidCode(secret, wrong, NOW));
    }

    @Test
    void codeFromTwoWindowsAgoIsInvalid() {
        String secret = TotpUtil.generateSecret();
        Instant old = NOW.minusSeconds(90);
        String code = TotpUtil.generateCode(secret, old);
        assertFalse(TotpUtil.isValidCode(secret, code, NOW));
    }

    @Test
    void codeFromPreviousWindowIsValid() {
        String secret = TotpUtil.generateSecret();
        Instant prev = NOW.minusSeconds(35);
        String code = TotpUtil.generateCode(secret, prev);
        assertTrue(TotpUtil.isValidCode(secret, code, NOW));
    }

    @Test
    void base32MatchesRfc4648Vectors() {
        assertEquals("MZXW6YTBOI", TotpUtil.base32Encode("foobar".getBytes(StandardCharsets.UTF_8)));
        assertArrayEquals("foobar".getBytes(StandardCharsets.UTF_8), TotpUtil.base32Decode("MZXW6YTBOI"));
    }

    @Test
    void generatedSecretIsBase32() {
        String secret = TotpUtil.generateSecret();
        assertEquals(32, secret.length());
        assertTrue(secret.matches("[A-Z2-7]+"));
    }

    @Test
    void base32SecretGivesRfc6238Code() {
        // RFC 6238 test key: ASCII "12345678901234567890", base32 encoded.
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        // At time 59 s the 8-digit RFC code is 94287082; keep the last 6 digits.
        assertEquals("287082", TotpUtil.generateCode(secret, Instant.ofEpochSecond(59)));
    }
}
