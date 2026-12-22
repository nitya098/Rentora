package com.rentora.repair;

import com.rentora.auth.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpRepairMailer implements RepairMailer {

    private static final Logger log = LoggerFactory.getLogger(SmtpRepairMailer.class);

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpRepairMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void update(String email, String name, String propertyNickname, String headline, String detail, String link) {
        send(email, headline + " · " + propertyNickname, """
                Hi %s,

                %s.
                %s
                See the ticket and reply here:
                %s
                """.formatted(name, headline, detail == null || detail.isBlank() ? "" : "\n“" + detail + "”\n", link));
    }

    @Override
    public void overdue(String email, String name, String propertyNickname, String ticket, String raisedAgo, String link) {
        send(email, "Waiting for your response: " + ticket + " · " + propertyNickname, """
                Hi %s,

                Your tenant reported “%s” %s and hasn't had a response yet. Please acknowledge it, even if
                the fix will take a while, so they know it's being looked at:
                %s
                """.formatted(name, ticket, raisedAgo, link));
    }

    private void send(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.mailFrom());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Could not send repair email '{}'", subject, e);
        }
    }
}
