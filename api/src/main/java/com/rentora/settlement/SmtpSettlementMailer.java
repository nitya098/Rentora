package com.rentora.settlement;

import com.rentora.auth.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpSettlementMailer implements SettlementMailer {

    private static final Logger log = LoggerFactory.getLogger(SmtpSettlementMailer.class);

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpSettlementMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void update(String email, String name, String propertyNickname, String headline, String detail, String link) {
        String subject = headline + " · " + propertyNickname;
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.mailFrom());
            message.setTo(email);
            message.setSubject(subject);
            message.setText("""
                    Hi %s,

                    %s.
                    %s
                    See the deposit settlement, with every deduction and its evidence:
                    %s
                    """.formatted(name, headline, detail == null || detail.isBlank() ? "" : "\n" + detail + "\n", link));
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Could not send settlement email '{}'", subject, e);
        }
    }
}
