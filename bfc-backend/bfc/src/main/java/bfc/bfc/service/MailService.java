package bfc.bfc.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {

    private static final Logger log = LoggerFactory.getLogger(MailService.class);

    private final JavaMailSender mailSender;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    // Sender address. Gmail SMTP rejects a message with no From header or a From
    // that is not the logged-in account, so always set it from the username.
    @Value("${spring.mail.username:}")
    private String mailUsername;

    public MailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /**
     * Send the password reset email. The link is built from the configured frontend URL.
     * When mail is disabled or sending fails, the link is written to the log instead of
     * failing the request (so the response cannot reveal whether the account exists).
     */
    public boolean sendPasswordResetEmail(String to, String token) {
        String link = frontendUrl + "/reset-password?token=" + token;
        if (!mailEnabled) {
            log.warn("Mail is disabled (app.mail.enabled=false). Password reset link for {}: {}", to, link);
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            setFrom(message);
            message.setTo(to);
            message.setSubject("BFC password reset");
            message.setText("Go to " + link + " to choose a new password. The link expires in 30 minutes.");
            mailSender.send(message);
            log.info("Password reset email sent to {}", to);
            return true;
        } catch (Exception e) {
            log.error("Could not send reset email to {}. Reset link: {}", to, link, e);
            return false;
        }
    }

    /** Send the 6-digit code that confirms a password change from the dashboard. */
    public boolean sendPasswordChangeCode(String to, String code) {
        if (!mailEnabled) {
            log.warn("Mail is disabled (app.mail.enabled=false). Password change code for {}: {}", to, code);
            return false;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            setFrom(message);
            message.setTo(to);
            message.setSubject("BFC password change code");
            message.setText("Your password change code is " + code + ". It expires in 15 minutes. "
                    + "If you did not ask for this, change your password now.");
            mailSender.send(message);
            log.info("Password change code sent to {}", to);
            return true;
        } catch (Exception e) {
            log.error("Could not send password change code to {}", to, e);
            return false;
        }
    }

    private void setFrom(SimpleMailMessage message) {
        if (mailUsername != null && !mailUsername.isBlank()) {
            message.setFrom(mailUsername.trim());
        }
    }
}
