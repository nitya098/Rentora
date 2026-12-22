package com.rentora.notify;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** The one place Rentora talks to the mail server. An interface so tests can replace it. */
public interface MailTransport {

    /** @throws org.springframework.mail.MailException if the server refuses or can't be reached */
    void send(SimpleMailMessage message);

    @Component
    class Smtp implements MailTransport {
        private final JavaMailSender sender;

        Smtp(JavaMailSender sender) {
            this.sender = sender;
        }

        @Override
        public void send(SimpleMailMessage message) {
            sender.send(message);
        }
    }
}
