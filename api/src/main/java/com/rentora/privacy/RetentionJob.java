package com.rentora.privacy;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes personal data that has served its purpose (DPDP Act 2023, s.8(7): erase once the purpose is met).
 * Each limit is in {@code docs/privacy.md}. Records of a tenancy are not touched: they are kept as evidence.
 *
 * <ul>
 *   <li>login code requests (email, IP address): 1 day after they were made; a code lives 10 minutes
 *   <li>sessions (device, IP address): 30 days after they expired, for investigating account misuse
 *   <li>in-app notifications: after 1 year; emails in the outbox are already purged after 30 days
 * </ul>
 */
@Component
@ConditionalOnProperty(name = "rentora.jobs.enabled", havingValue = "true", matchIfMissing = true)
public class RetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    static final Duration LOGIN_CHALLENGES = Duration.ofDays(1);
    static final Duration EXPIRED_SESSIONS = Duration.ofDays(30);
    static final Duration NOTIFICATIONS = Duration.ofDays(365);

    private final Retention retention;

    public RetentionJob(Retention retention) {
        this.retention = retention;
    }

    @Scheduled(cron = "${rentora.privacy.retention-cron:0 17 3 * * *}", zone = "Asia/Kolkata")
    public void run() {
        Retention.Purged purged = retention.purge();
        if (purged.total() > 0) {
            log.info("Retention: deleted {} login code request(s), {} session(s), {} notification(s)",
                    purged.loginChallenges(), purged.sessions(), purged.notifications());
        }
    }

    /** The purge itself, separate from the schedule so tests and operators can run it. */
    @Component
    public static class Retention {

        private final JdbcClient jdbc;
        private final Clock clock;

        public Retention(JdbcClient jdbc, Clock clock) {
            this.jdbc = jdbc;
            this.clock = clock;
        }

        public record Purged(int loginChallenges, int sessions, int notifications) {
            public int total() {
                return loginChallenges + sessions + notifications;
            }
        }

        @Transactional
        public Purged purge() {
            Instant now = clock.instant();
            int challenges = jdbc.sql("DELETE FROM login_challenges WHERE created_at < ?")
                    .param(Timestamp.from(now.minus(LOGIN_CHALLENGES))).update();
            Timestamp sessionCutoff = Timestamp.from(now.minus(EXPIRED_SESSIONS));
            // Rotation links tokens; unlink the ones that point at tokens about to go.
            jdbc.sql("""
                    UPDATE refresh_tokens SET replaced_by = NULL
                    WHERE replaced_by IN (SELECT id FROM refresh_tokens WHERE expires_at < ?)""")
                    .param(sessionCutoff).update();
            int sessions = jdbc.sql("DELETE FROM refresh_tokens WHERE expires_at < ?").param(sessionCutoff).update();
            int notifications = jdbc.sql("DELETE FROM notifications WHERE created_at < ?")
                    .param(Timestamp.from(now.minus(NOTIFICATIONS))).update();
            return new Purged(challenges, sessions, notifications);
        }
    }
}
