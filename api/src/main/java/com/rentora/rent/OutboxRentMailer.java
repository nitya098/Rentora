package com.rentora.rent;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class OutboxRentMailer implements RentMailer {

    private final Notifier notifier;

    OutboxRentMailer(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void receiptIssued(String email, String name, String propertyNickname, String amount, String receiptNumber,
            String link) {
        send(email, "Receipt " + receiptNumber + " · " + amount + " for " + propertyNickname, """
                Hi %s,

                A payment of %s for %s has been recorded on Rentora. Receipt number: %s.

                Download the receipt and see the full rent statement here:
                %s
                """.formatted(name, amount, propertyNickname, receiptNumber, link), link);
    }

    @Override
    public void paymentReported(String landlordEmail, String landlordName, String tenantName, String propertyNickname,
            String amount, String link) {
        send(landlordEmail, tenantName + " says they paid " + amount + " for " + propertyNickname, """
                Hi %s,

                %s has reported paying you %s for %s outside Rentora (cash, UPI or bank transfer).

                Please confirm it if you received the money, or reject it with a reason. It isn't counted
                until you confirm:
                %s
                """.formatted(landlordName, tenantName, amount, propertyNickname, link), link);
    }

    @Override
    public void reminder(String email, String name, String propertyNickname, List<String> lines, boolean overdue,
            String link) {
        String subject = (overdue ? "Overdue: rent for " : "Rent reminder for ") + propertyNickname;
        send(email, subject, """
                Hi %s,

                %s

                %s

                Pay online or see your statement here:
                %s
                """.formatted(name,
                overdue ? "These payments for " + propertyNickname + " are past their due date:"
                        : "Rent for " + propertyNickname + " is due soon:",
                "  • " + String.join("\n  • ", lines), link), link);
    }

    @Override
    public void overdueNotice(String landlordEmail, String landlordName, String propertyNickname, List<String> lines,
            String link) {
        send(landlordEmail, "Rent overdue for " + propertyNickname, """
                Hi %s,

                These payments for %s are past their due date. Your tenants have been reminded.

                %s

                If you were paid outside Rentora, record the payment so the statement stays accurate:
                %s
                """.formatted(landlordName, propertyNickname, "  • " + String.join("\n  • ", lines), link), link);
    }

    /** Written to the outbox in the caller's transaction; sent once it commits (ADR 0014). */
    private void send(String to, String subject, String body, String link) {
        notifier.notify(Notice.of(to, Category.RENT, subject, body, link));
    }
}
