package bfc.bfc.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;

/**
 * Small RFC 6238 TOTP helper (HMAC-SHA1, 6 digits, 30 second step).
 * The secret is base32 (RFC 4648), the format authenticator apps expect.
 */
public final class TotpUtil {

    private static final int DIGITS = 6;
    private static final int STEP_SECONDS = 30;
    private static final char[] ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".toCharArray();

    private TotpUtil() {
    }

    /** Random base32 secret, 20 bytes (160 bits). */
    public static String generateSecret() {
        byte[] bytes = new byte[20];
        new SecureRandom().nextBytes(bytes);
        return base32Encode(bytes);
    }

    /** 6-digit code for the time step that contains {@code at}. */
    public static String generateCode(String secret, Instant at) {
        return generateCode(secret, at, DIGITS);
    }

    public static String generateCode(String secret, Instant at, int digits) {
        byte[] key = base32Decode(secret);
        long counter = Math.floorDiv(at.getEpochSecond(), STEP_SECONDS);
        return hotp(key, counter, digits);
    }

    /**
     * True if {@code code} matches the current window or the previous
     * {@code toleranceWindows} windows.
     */
    public static boolean isValidCode(String secret, String code, Instant at) {
        return isValidCode(secret, code, at, 1);
    }

    public static boolean isValidCode(String secret, String code, Instant at, int toleranceWindows) {
        if (secret == null || secret.isBlank() || code == null || code.length() != DIGITS) {
            return false;
        }
        byte[] key = base32Decode(secret);
        long nowCounter = Math.floorDiv(at.getEpochSecond(), STEP_SECONDS);
        for (int offset = -toleranceWindows; offset <= 0; offset++) {
            if (hotp(key, nowCounter + offset, DIGITS).equals(code)) {
                return true;
            }
        }
        return false;
    }

    static String hotp(byte[] key, long counter, int digits) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            // RFC 4226: the counter is an 8-byte big-endian value.
            byte[] msg = new byte[8];
            long c = counter;
            for (int i = 7; i >= 0; i--) {
                msg[i] = (byte) (c & 0xff);
                c >>= 8;
            }
            byte[] macBytes = mac.doFinal(msg);
            int offset = macBytes[macBytes.length - 1] & 0x0f;
            int binary = ((macBytes[offset] & 0x7f) << 24)
                    | ((macBytes[offset + 1] & 0xff) << 16)
                    | ((macBytes[offset + 2] & 0xff) << 8)
                    | (macBytes[offset + 3] & 0xff);
            int code = binary % (int) Math.pow(10, digits);
            String s = Integer.toString(code);
            while (s.length() < digits) {
                s = "0" + s;
            }
            return s;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static String base32Encode(byte[] data) {
        StringBuilder sb = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xff);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                sb.append(ALPHABET[(buffer >> (bitsLeft - 5)) & 0x1f]);
                bitsLeft -= 5;
            }
        }
        if (bitsLeft > 0) {
            sb.append(ALPHABET[(buffer << (5 - bitsLeft)) & 0x1f]);
        }
        return sb.toString();
    }

    static byte[] base32Decode(String s) {
        String clean = s.replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int buffer = 0;
        int bitsLeft = 0;
        for (char c : clean.toCharArray()) {
            int val = indexOf(c);
            if (val < 0) {
                throw new IllegalArgumentException("Invalid base32 character: " + c);
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                out.write((buffer >> (bitsLeft - 8)) & 0xff);
                bitsLeft -= 8;
            }
        }
        return out.toByteArray();
    }

    private static int indexOf(char c) {
        for (int i = 0; i < ALPHABET.length; i++) {
            if (ALPHABET[i] == c) {
                return i;
            }
        }
        return -1;
    }
}
