package com.rentora.inspection;

import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
class OutboxInspectionMailer implements InspectionMailer {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(ZoneId.of("Asia/Kolkata"));

    private final Notifier notifier;

    OutboxInspectionMailer(Notifier notifier) {
        this.notifier = notifier;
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
                """.formatted(reviewerName, completedBy, kind, propertyNickname, DATE.format(deadline), link), link);
    }

    @Override
    public void locked(String email, String name, String propertyNickname, String link, InspectionType type) {
        String kind = InspectionService.label(type);
        send(email, "The " + kind + " report for " + propertyNickname + " is locked", """
                Hi %s,

                The %s inspection for %s is now locked. Nobody can change it; later corrections are added
                as dated amendments. You can download the signed report as a PDF here:
                %s
                """.formatted(name, kind, propertyNickname, link), link);
    }

    /** Written to the outbox in the caller's transaction; sent once it commits (ADR 0014). */
    private void send(String to, String subject, String body, String link) {
        notifier.notify(Notice.of(to, Category.INSPECTION, subject, body, link));
    }
}
