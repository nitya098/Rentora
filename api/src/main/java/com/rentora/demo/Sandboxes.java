package com.rentora.demo;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Which accounts and tenancies belong to a demo sandbox (ADR 0018). Features that would reach outside the
 * application (email, payment gateways, AI providers) or across the sandbox boundary ask here first. The database
 * enforces the boundary too: see V13.
 */
@Component
public class Sandboxes {

    /** The domain of every sandbox account: reserved by RFC 2606, so no mail can be delivered to it. */
    public static final String EMAIL_DOMAIN = "demo.rentora.invalid";

    private final JdbcClient jdbc;

    public Sandboxes(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UUID> ofUser(UUID userId) {
        return jdbc.sql("SELECT sandbox_id FROM users WHERE id = ?").param(userId).query(UUID.class).optional();
    }

    public Optional<UUID> ofTenancy(UUID tenancyId) {
        return jdbc.sql("SELECT sandbox_id FROM tenancies WHERE id = ?").param(tenancyId).query(UUID.class).optional();
    }

    public boolean isSandboxUser(UUID userId) {
        return ofUser(userId).isPresent();
    }

    public boolean isSandboxTenancy(UUID tenancyId) {
        return ofTenancy(tenancyId).isPresent();
    }

    /** Whether the user may join the tenancy: both real, or both in the same sandbox. */
    public boolean sameWorld(UUID userId, UUID tenancyId) {
        return ofUser(userId).equals(ofTenancy(tenancyId));
    }
}
