package bfc.bfc.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QrCodeServiceTest {

    @Test
    void qrCodeIsGeneratedAsDataUri() throws Exception {
        String uri = new QrCodeService().toDataUri("otpauth://totp/admin@bfc.com?secret=0123456789abcdef0123456789abcdef");
        assertNotNull(uri);
        assertTrue(uri.startsWith("data:image/png;base64,"));
        assertTrue(uri.length() > 1000);
    }
}
