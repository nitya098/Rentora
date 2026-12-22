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
 * Which accounts are suspended, for the per-request access-token check. Reloaded from the database at most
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

    public SuspendedUsers(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public boolean isSuspended(UUID userId) {
        if (loadedAt.plus(MAX_AGE).isBefore(clock.instant())) {
            reload();
        }
        return suspended.contains(userId);
    }

    /** Called after a suspension or restore on this instance, so it applies here at once. */
    public synchronized void reload() {
        suspended = Set.copyOf(new HashSet<>(jdbc.sql("SELECT id FROM users WHERE suspended_at IS NOT NULL").query(UUID.class).list()));
        loadedAt = clock.instant();
    }
}
