package com.rentora.tenancy.invite;

import com.rentora.auth.AuthProperties;
import com.rentora.tenancy.TenancyRole;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
class SmtpInviteMailer implements InviteMailer {

    private final JavaMailSender mailSender;
    private final AuthProperties properties;

    SmtpInviteMailer(JavaMailSender mailSender, AuthProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void sendInvite(String email, String inviterName, String propertyNickname, TenancyRole role, String link) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.mailFrom());
        message.setTo(email);
        message.setSubject(inviterName + " invited you to " + propertyNickname + " on Rentora");
        message.setText("""
                %s has invited you to join the tenancy for %s on Rentora as the %s.

                Rentora keeps one shared record of the flat's condition, rent and deposit, so move-out is
                settled with evidence.

                Open this link to review the details and join:
                %s

                The link works once and expires in 7 days. If you weren't expecting this, you can ignore it.
                """.formatted(inviterName, propertyNickname, role.label(), link));
        mailSender.send(message);
    }
}
