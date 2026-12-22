package com.rentora.inspection;

import com.rentora.auth.AuthProperties;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpInspectionMailer implements InspectionMailer {

    private static final Logger log = LoggerFactory.getLogger(SmtpInspectionMailer.class);
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpInspectionMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void reviewRequested(String email, String reviewerName, String completedBy, String propertyNickname,
            Instant deadline, String link, InspectionType type) {
        String kind = InspectionService.label(type);
        send(email, "Please review the " + kind + " inspection for " + propertyNickname, """
                Hi %s,

                %s has completed the %s inspection for %s on Rentora.

                Please go through each item and accept it or dispute it, then sign. Disputes stay on the
                record with your reason and photos, so they matter later.

                Review by %s IST:
                %s

                If you don't respond by then, the report is locked showing "no response" from you. It is
                never treated as agreement.
                """.formatted(reviewerName, completedBy, kind, propertyNickname, DATE.format(deadline), link));
    }

    @Override
    public void locked(String email, String name, String propertyNickname, String link, InspectionType type) {
        String kind = InspectionService.label(type);
        send(email, "The " + kind + " report for " + propertyNickname + " is locked", """
                Hi %s,

                The %s inspection for %s is now locked. Nobody can change it; later corrections are added
                as dated amendments. You can download the signed report as a PDF here:
                %s
                """.formatted(name, kind, propertyNickname, link));
    }

    /** Notification emails are best-effort: a mail outage must not undo a signature or a lock. */
    private void send(String to, String subject, String body) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(properties.mailFrom());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
        } catch (MailException e) {
            log.warn("Could not send inspection email '{}'", subject, e);
        }
    }
}
