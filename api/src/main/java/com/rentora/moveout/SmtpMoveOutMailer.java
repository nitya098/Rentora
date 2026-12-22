package com.rentora.moveout;

import com.rentora.auth.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpMoveOutMailer implements MoveOutMailer {

    private static final Logger log = LoggerFactory.getLogger(SmtpMoveOutMailer.class);

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpMoveOutMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void noticeGiven(String email, String name, String givenBy, String propertyNickname, String moveOutDate,
            String link) {
        send(email, givenBy + " has given notice for " + propertyNickname, """
                Hi %s,

                %s has given notice to end the tenancy of %s. The last day is %s.

                Rent is adjusted to end on that day. Two weeks before, you can start the move-out inspection
                together; Rentora compares every item with the signed move-in record.

                %s
                """.formatted(name, givenBy, propertyNickname, moveOutDate, link));
    }

    @Override
    public void noticeWithdrawn(String email, String name, String withdrawnBy, String propertyNickname, String link) {
        send(email, "Notice withdrawn for " + propertyNickname, """
                Hi %s,

                %s has withdrawn their notice for %s. The tenancy continues on the agreed terms, and rent is
                charged as before.

                %s
                """.formatted(name, withdrawnBy, propertyNickname, link));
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
            log.warn("Could not send move-out email '{}'", subject, e);
        }
    }
}
