package com.rentora.notify;

import com.rentora.config.RentoraProperties;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Records a notice in the caller's transaction: an outbox email (unless the person turned the category off) and
 * an in-app notification for account holders. Nothing is sent until that transaction commits; then the
 * dispatcher is woken to send straight away (ADR 0014).
 */
@Component
public class Notifier {

    private final JdbcClient jdbc;
    private final OutboxDispatcher dispatcher;
    private final RentoraProperties app;
    private final Clock clock;

    public Notifier(JdbcClient jdbc, OutboxDispatcher dispatcher, RentoraProperties app, Clock clock) {
        this.jdbc = jdbc;
        this.dispatcher = dispatcher;
        this.app = app;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void notify(Notice notice) {
        Instant now = clock.instant();
        String email = notice.email().trim().toLowerCase(Locale.ROOT);
        Optional<UUID> user = jdbc.sql("SELECT id FROM users WHERE email = ?").param(email).query(UUID.class).optional();

        if (user.isPresent() && notice.inApp()) {
            jdbc.sql("""
                    INSERT INTO notifications (id, user_id, tenancy_id, category, title, body, link, created_at)
                    VALUES (?, ?, (SELECT id FROM tenancies WHERE id = ?), ?, ?, ?, ?, ?)""")
                    .params(UUID.randomUUID(), user.get(), notice.tenancyId(), notice.category().name(), cut(notice.subject(), 300),
                            cut(notice.summary(), 600), path(notice.link()), Timestamp.from(now))
                    .update();
        }
        if (user.isPresent() && notice.category().optional() && !emailEnabled(user.get(), notice.category())) {
            return;
        }
        if (email.endsWith(".invalid")) {
            // Demo sandbox and deleted accounts (RFC 2606 reserved domain): in-app only, never an email.
            return;
        }
        jdbc.sql("""
                INSERT INTO outbox_emails (id, recipient, subject, body, category, sensitive, next_attempt_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(UUID.randomUUID(), email, cut(notice.subject(), 300), notice.body(), notice.category().name(), notice.sensitive(),
                        Timestamp.from(now), Timestamp.from(now))
                .update();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatcher.kick();
                }
            });
        } else {
            dispatcher.kick();
        }
    }

    boolean emailEnabled(UUID userId, Category category) {
        return jdbc.sql("SELECT email_enabled FROM notification_preferences WHERE user_id = ? AND category = ?")
                .params(userId, category.name()).query(Boolean.class).optional().orElse(true);
    }

    /** In-app links are paths, so they work on whichever host the app is opened. */
    String path(String link) {
        if (link == null) {
            return null;
        }
        String base = app.webUrl().replaceAll("/+$", "");
        return link.startsWith(base) ? cut(link.substring(base.length()), 500) : null;
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
