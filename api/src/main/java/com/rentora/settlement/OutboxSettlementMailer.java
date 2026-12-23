package com.rentora.settlement;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import org.springframework.stereotype.Component;

@Component
class OutboxSettlementMailer implements SettlementMailer {

    private final Notifier notifier;

    OutboxSettlementMailer(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void update(String email, String name, String propertyNickname, String headline, String detail, String link) {
        String subject = headline + " · " + propertyNickname;
        notifier.notify(Notice.of(email, Category.SETTLEMENT, subject, """
                Hi %s,

                %s.
                %s
                See the deposit settlement, with every deduction and its evidence:
                %s
                """.formatted(name, headline, detail == null || detail.isBlank() ? "" : "\n" + detail + "\n", link), link));
    }
}
