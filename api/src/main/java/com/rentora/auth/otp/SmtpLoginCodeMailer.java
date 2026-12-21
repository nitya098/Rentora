package com.rentora.auth.otp;

import com.rentora.auth.AuthProperties;
import java.time.Duration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Sends login codes over SMTP: Mailpit locally, a real provider when deployed. */
@Component
class SmtpLoginCodeMailer implements LoginCodeMailer {

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpLoginCodeMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void sendLoginCode(String email, String code, Duration validFor) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject(code + " is your Rentora login code");
        message.setText("""
                Your Rentora login code is: %s

                It expires in %d minutes and can be used once.

                If you didn't try to log in, you can ignore this email. Nobody can log in without this code.
                """.formatted(code, validFor.toMinutes()));
        mailSender.send(message);
    }
}
