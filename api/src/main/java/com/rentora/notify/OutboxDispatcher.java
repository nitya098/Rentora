package com.rentora.notify;

import com.rentora.auth.AuthProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Sends outbox emails. Rows are claimed with {@code FOR UPDATE SKIP LOCKED} and a short lease, then sent with no
 * transaction open, so several API instances can dispatch together, a slow mail server never holds a database
 * connection, and a crash mid-send only delays a message until its lease ends. Failures back off exponentially;
 * after {@link #MAX_ATTEMPTS} the message is marked DEAD and shown to administrators.
 */
@Component
public class OutboxDispatcher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);

    static final int MAX_ATTEMPTS = 8;
    static final int BATCH = 20;
    static final Duration LEASE = Duration.ofMinutes(2);
    static final Duration FIRST_RETRY = Duration.ofSeconds(30);
    static final Duration MAX_RETRY = Duration.ofHours(6);
    static final String CLEARED = "[Removed after sending: it contained a one-time code or an invite link.]";

    private final JdbcClient jdbc;
    private final MailTransport mail;
    private final AuthProperties auth;
    private final Clock clock;
    private final boolean enabled;
    private final ReentrantLock running = new ReentrantLock();
    private final AtomicBoolean again = new AtomicBoolean();
    private final Counter sent;
    private final Counter failed;
    private final Counter dead;

    public OutboxDispatcher(JdbcClient jdbc, MailTransport mail, AuthProperties auth, Clock clock, MeterRegistry metrics,
            @Value("${rentora.outbox.dispatch-enabled:true}") boolean enabled) {
        this.jdbc = jdbc;
        this.mail = mail;
        this.auth = auth;
        this.clock = clock;
        this.enabled = enabled;
        this.sent = Counter.builder("rentora.emails").tag("outcome", "sent").register(metrics);
        this.failed = Counter.builder("rentora.emails").tag("outcome", "failed").register(metrics);
        this.dead = Counter.builder("rentora.emails").tag("outcome", "dead").register(metrics);
        Gauge.builder("rentora.outbox.pending", () -> count("PENDING")).description("Emails waiting to be sent").register(metrics);
        Gauge.builder("rentora.outbox.dead", () -> count("DEAD")).description("Emails given up on").register(metrics);
    }

    /** Sends what's due now, on a virtual thread, without making the caller wait. */
    public void kick() {
        if (enabled) {
            Thread.ofVirtual().name("outbox-kick").start(this::dispatchDue);
        }
    }

    /** Safety net for kicks lost to a restart, and the retry schedule. */
    @Scheduled(fixedDelayString = "${rentora.outbox.poll-every:PT15S}", initialDelayString = "PT10S")
    void poll() {
        if (enabled) {
            dispatchDue();
        }
    }

    /** Sends every due email; returns how many were sent. Concurrent calls coalesce into one more pass. */
    public int dispatchDue() {
        if (!running.tryLock()) {
            again.set(true);
            return 0;
        }
        int total = 0;
        try {
            do {
                again.set(false);
                List<Row> batch;
                while (!(batch = claim()).isEmpty()) {
                    for (Row row : batch) {
                        total += send(row) ? 1 : 0;
                    }
                }
            } while (again.get());
        } finally {
            running.unlock();
        }
        return total;
    }

    record Row(UUID id, String recipient, String subject, String body, boolean sensitive, int attempts) {}

    private List<Row> claim() {
        Instant now = clock.instant();
        return jdbc.sql("""
                UPDATE outbox_emails SET claimed_until = ?
                WHERE id IN (
                    SELECT id FROM outbox_emails
                    WHERE status = 'PENDING' AND next_attempt_at <= ? AND (claimed_until IS NULL OR claimed_until < ?)
                    ORDER BY created_at LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING id, recipient, subject, body, sensitive, attempts""")
                .params(Timestamp.from(now.plus(LEASE)), Timestamp.from(now), Timestamp.from(now), BATCH)
                .query((rs, n) -> new Row(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getBoolean(5), rs.getInt(6)))
                .list();
    }

    private boolean send(Row row) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(auth.mailFrom());
            message.setTo(row.recipient());
            message.setSubject(row.subject());
            message.setText(row.body());
            mail.send(message);
        } catch (MailException | IllegalStateException e) {
            int attempts = row.attempts() + 1;
            boolean giveUp = attempts >= MAX_ATTEMPTS;
            Instant next = clock.instant().plus(backoff(attempts));
            jdbc.sql("""
                    UPDATE outbox_emails SET attempts = ?, status = ?, next_attempt_at = ?, claimed_until = NULL, last_error = ?,
                      body = CASE WHEN ? AND sensitive THEN ? ELSE body END
                    WHERE id = ?""")
                    .params(attempts, giveUp ? "DEAD" : "PENDING", Timestamp.from(next), cut(e.getClass().getSimpleName() + ": " + e.getMessage()),
                            giveUp, CLEARED, row.id())
                    .update();
            (giveUp ? dead : failed).increment();
            // Sensitive subjects (login codes) never go to the logs.
            log.warn("Email {} not sent (attempt {} of {}): {}", row.sensitive() ? row.id() : "'" + row.subject() + "'", attempts,
                    MAX_ATTEMPTS, e.getMessage());
            return false;
        }
        jdbc.sql("""
                UPDATE outbox_emails SET status = 'SENT', sent_at = ?, attempts = attempts + 1, claimed_until = NULL,
                  body = CASE WHEN sensitive THEN ? ELSE body END
                WHERE id = ?""")
                .params(Timestamp.from(clock.instant()), CLEARED, row.id())
                .update();
        sent.increment();
        return true;
    }

    /** 30 s, 1 min, 2 min, 4 min… capped at 6 hours. */
    static Duration backoff(int attempts) {
        Duration d = FIRST_RETRY.multipliedBy(1L << Math.min(attempts - 1, 20));
        return d.compareTo(MAX_RETRY) > 0 ? MAX_RETRY : d;
    }

    /** Sent emails are kept 30 days for support, then deleted. */
    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Kolkata")
    void purge() {
        if (enabled) {
            int removed = jdbc.sql("DELETE FROM outbox_emails WHERE status = 'SENT' AND sent_at < ?")
                    .param(Timestamp.from(clock.instant().minus(Duration.ofDays(30)))).update();
            if (removed > 0) {
                log.info("Deleted {} sent emails older than 30 days", removed);
            }
        }
    }

    private double count(String status) {
        try {
            return jdbc.sql("SELECT count(*) FROM outbox_emails WHERE status = ?").param(status).query(Long.class).single();
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private static String cut(String s) {
        return s == null ? null : s.length() > 500 ? s.substring(0, 500) : s;
    }
}
