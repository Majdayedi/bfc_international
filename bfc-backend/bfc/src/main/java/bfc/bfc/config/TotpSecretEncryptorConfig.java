package bfc.bfc.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TotpSecretEncryptorConfig {

    @Bean
    public TotpSecretEncryptor totpSecretEncryptor(@Value("${app.totp.encryption-key}") String base64Key) {
        return new TotpSecretEncryptor(base64Key);
    }
}
