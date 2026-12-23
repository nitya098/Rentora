package com.rentora.moveout;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import org.springframework.stereotype.Component;

@Component
class OutboxMoveOutMailer implements MoveOutMailer {

    private final Notifier notifier;

    OutboxMoveOutMailer(Notifier notifier) {
        this.notifier = notifier;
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
                """.formatted(name, givenBy, propertyNickname, moveOutDate, link), link);
    }

    @Override
    public void noticeWithdrawn(String email, String name, String withdrawnBy, String propertyNickname, String link) {
        send(email, "Notice withdrawn for " + propertyNickname, """
                Hi %s,

                %s has withdrawn their notice for %s. The tenancy continues on the agreed terms, and rent is
                charged as before.

                %s
                """.formatted(name, withdrawnBy, propertyNickname, link), link);
    }

    /** Written to the outbox in the caller's transaction; sent once it commits (ADR 0014). */
    private void send(String to, String subject, String body, String link) {
        notifier.notify(Notice.of(to, Category.MOVE_OUT, subject, body, link));
    }
}
