package com.rentora.repair;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import org.springframework.stereotype.Component;

@Component
class OutboxRepairMailer implements RepairMailer {

    private final Notifier notifier;

    OutboxRepairMailer(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void update(String email, String name, String propertyNickname, String headline, String detail, String link) {
        send(email, headline + " · " + propertyNickname, """
                Hi %s,

                %s.
                %s
                See the ticket and reply here:
                %s
                """.formatted(name, headline, detail == null || detail.isBlank() ? "" : "\n“" + detail + "”\n", link), link);
    }

    @Override
    public void overdue(String email, String name, String propertyNickname, String ticket, String raisedAgo, String link) {
        send(email, "Waiting for your response: " + ticket + " · " + propertyNickname, """
                Hi %s,

                Your tenant reported “%s” %s and hasn't had a response yet. Please acknowledge it, even if
                the fix will take a while, so they know it's being looked at:
                %s
                """.formatted(name, ticket, raisedAgo, link), link);
    }

    /** Written to the outbox in the caller's transaction; sent once it commits (ADR 0014). */
    private void send(String to, String subject, String body, String link) {
        notifier.notify(Notice.of(to, Category.REPAIRS, subject, body, link));
    }
}
