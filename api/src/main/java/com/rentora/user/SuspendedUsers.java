package com.rentora.user;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Which accounts are suspended or deleted, for the per-request access-token check. Reloaded from the database at most
 * every {@link #MAX_AGE}, so a suspension made on another API instance applies within that time without a
 * database query on every request. Access tokens live 15 minutes; this closes that window to 30 seconds.
 */
@Component
public class SuspendedUsers {

    static final Duration MAX_AGE = Duration.ofSeconds(30);

    private final JdbcClient jdbc;
    private final Clock clock;
    private volatile Set<UUID> suspended = Set.of();
    private volatile Instant loadedAt = Instant.MIN;
    private final java.util.concurrent.locks.ReentrantLock refreshing = new java.util.concurrent.locks.ReentrantLock();

    public SuspendedUsers(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public boolean isSuspended(UUID userId) {
        // One request refreshes a stale set; the others use the current one rather than queue behind it.
        // (A lock that makes requests wait here, holding no connection while the refresher waits for one,
        // exhausted the pool under load: see docs/performance.md.)
        if (loadedAt == Instant.MIN) {
            reload(); // Never loaded: wait for it once, so no suspended account slips through at startup.
        } else if (loadedAt.plus(MAX_AGE).isBefore(clock.instant()) && refreshing.tryLock()) {
            try {
                if (loadedAt.plus(MAX_AGE).isBefore(clock.instant())) {
                    load();
                }
            } finally {
                refreshing.unlock();
            }
        }
        return suspended.contains(userId);
    }

    /** Called after a suspension or restore on this instance, so it applies here at once. */
    public void reload() {
        refreshing.lock();
        try {
            load();
        } finally {
            refreshing.unlock();
        }
    }

    private void load() {
        suspended = Set.copyOf(new HashSet<>(jdbc.sql("SELECT id FROM users WHERE suspended_at IS NOT NULL OR deleted_at IS NOT NULL").query(UUID.class).list()));
        loadedAt = clock.instant();
    }
}
