package com.rentora.auth.otp;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Login codes go through the outbox like every email, and are sent as soon as the request commits. */
@Component
class OutboxLoginCodeMailer implements LoginCodeMailer {

    private final Notifier notifier;

    OutboxLoginCodeMailer(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void sendLoginCode(String email, String code, Duration validFor) {
        // Not shown in the app, and the code is wiped from the outbox once sent.
        notifier.notify(new Notice(email, Category.ACCOUNT, code + " is your Rentora login code", """
                Your Rentora login code is: %s

                It expires in %d minutes and can be used once.

                If you didn't try to log in, you can ignore this email. Nobody can log in without this code.
                """.formatted(code, validFor.toMinutes()), null, false, true));
    }
}
