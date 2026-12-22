package com.rentora.tenancy.invite;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import com.rentora.tenancy.TenancyRole;
import org.springframework.stereotype.Component;

@Component
class OutboxInviteMailer implements InviteMailer {

    private final Notifier notifier;

    OutboxInviteMailer(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void sendInvite(String email, String inviterName, String propertyNickname, TenancyRole role, String link) {
        // The link is a one-time secret: wiped from the outbox once sent, and never stored as an in-app notification.
        notifier.notify(new Notice(email, Category.ACCOUNT, inviterName + " invited you to " + propertyNickname + " on Rentora", """
                %s has invited you to join the tenancy for %s on Rentora as the %s.

                Rentora keeps one shared record of the flat's condition, rent and deposit, so move-out is
                settled with evidence.

                Open this link to review the details and join:
                %s

                The link works once and expires in 7 days. If you weren't expecting this, you can ignore it.
                """.formatted(inviterName, propertyNickname, role.label(), link), null, false, true));
    }
}
