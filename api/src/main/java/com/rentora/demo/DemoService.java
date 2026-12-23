package com.rentora.demo;

import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.web.ApiException;
import com.rentora.user.Terms;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Starts, switches and ends demo sandboxes (ADR 0018). A sandbox is two fictional accounts (a tenant and a
 * landlord) and a seeded tenancy, isolated from real data and deleted when it expires.
 */
@Service
public class DemoService {

    private static final Logger log = LoggerFactory.getLogger(DemoService.class);

    public enum Role { TENANT, LANDLORD }

    /** A new or switched-to demo account, ready for a session. */
    public record DemoAccount(User user, UUID sandboxId, Role role) {}

    private final DemoProperties properties;
    private final DemoSeeder seeder;
    private final SandboxPurge purge;
    private final UserRepository users;
    private final JdbcClient jdbc;
    private final TransactionTemplate tx;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    private final MeterRegistry meters;


    public DemoService(DemoProperties properties, DemoSeeder seeder, SandboxPurge purge, UserRepository users, JdbcClient jdbc,
            TransactionTemplate tx, RateLimiter rateLimiter, Clock clock, MeterRegistry meters) {

        this.meters = meters;
        Gauge.builder("rentora.demo.sandboxes", this, DemoService::active).description("Demo sandboxes not yet expired")
                .register(meters);
        this.properties = properties;
        this.seeder = seeder;
        this.purge = purge;
        this.users = users;
        this.jdbc = jdbc;
        this.tx = tx;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    public boolean enabled() {
        return properties.enabled();
    }

    public Duration lifetime() {
        return properties.lifetime();
    }

    public long active() {
        return jdbc.sql("SELECT count(*) FROM demo_sandboxes WHERE expires_at > ?")
                .param(Timestamp.from(clock.instant())).query(Long.class).single();
    }

    /** Creates and seeds a sandbox, all or nothing, and returns the account to sign in as. */
    public DemoAccount start(Role role, String clientIp) {
        requireEnabled();
        rateLimiter.check("demo:ip:" + clientIp, properties.perIpPerHour(), Duration.ofHours(1));
        if (active() >= properties.maxActive()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "The demo is busy",
                    "Too many people are trying the demo right now. Please try again in a few minutes.");
        }
        long started = System.nanoTime();
        DemoAccount account = tx.execute(status -> {
            Instant now = clock.instant();
            UUID sandboxId = UUID.randomUUID();
            jdbc.sql("INSERT INTO demo_sandboxes (id, created_at, expires_at) VALUES (?, ?, ?)")
                    .params(sandboxId, Timestamp.from(now), Timestamp.from(now.plus(properties.lifetime()))).update();
            User tenant = account(sandboxId, "tenant", "Asha Rao", now);
            User landlord = account(sandboxId, "landlord", "Ravi Kumar", now);
            jdbc.sql("UPDATE demo_sandboxes SET tenant_user_id = ?, landlord_user_id = ? WHERE id = ?")
                    .params(tenant.getId(), landlord.getId(), sandboxId).update();
            seeder.seed(tenant.getId(), landlord.getId());
            return new DemoAccount(role == Role.TENANT ? tenant : landlord, sandboxId, role);
        });
        Counter.builder("rentora.demo.started").description("Demo sandboxes started").tag("role", role.name().toLowerCase(Locale.ROOT))
                .register(meters).increment();
        log.info("Demo sandbox {} started as {} in {} ms", account.sandboxId(), role, (System.nanoTime() - started) / 1_000_000);
        return account;
    }

    /** The other side of the caller's sandbox. */
    public DemoAccount switchSides(UUID userId) {
        requireEnabled();
        Sandbox sandbox = sandboxOf(userId);
        boolean nowTenant = !sandbox.tenantId().equals(userId);
        User other = users.findById(nowTenant ? sandbox.tenantId() : sandbox.landlordId()).orElseThrow(DemoService::notInDemo);
        return new DemoAccount(other, sandbox.id(), nowTenant ? Role.TENANT : Role.LANDLORD);
    }

    /** Deletes the caller's sandbox now, with both accounts and everything in it. */
    public void end(UUID userId) {
        Sandbox sandbox = sandboxOf(userId);
        purge.purge(sandbox.id());
        log.info("Demo sandbox {} ended by its user", sandbox.id());
    }

    /** Deletes every expired sandbox. Runs whether or not the demo is enabled, so turning it off cleans up. */
    public int purgeExpired() {
        int purged = 0;
        for (UUID id : purge.expired(clock.instant())) {
            try {
                purge.purge(id);
                purged++;
            } catch (RuntimeException e) {
                log.error("Could not delete expired demo sandbox {}", id, e);
            }
        }
        return purged;
    }

    private User account(UUID sandboxId, String role, String name, Instant now) {
        User user = User.sandbox(sandboxId, role + "-" + sandboxId + "@" + Sandboxes.EMAIL_DOMAIN, name, now);
        // Starting the demo means agreeing to the terms; the demo page says so next to the buttons.
        user.acceptTerms(Terms.CURRENT_VERSION, now);
        return users.saveAndFlush(user);
    }

    private record Sandbox(UUID id, UUID tenantId, UUID landlordId) {}

    private Sandbox sandboxOf(UUID userId) {
        return jdbc.sql("""
                SELECT s.id, s.tenant_user_id, s.landlord_user_id FROM demo_sandboxes s
                JOIN users u ON u.sandbox_id = s.id WHERE u.id = ? AND s.expires_at > ?""")
                .params(userId, Timestamp.from(clock.instant()))
                .query((rs, n) -> new Sandbox(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class)))
                .optional().orElseThrow(DemoService::notInDemo);
    }

    private void requireEnabled() {
        if (!properties.enabled()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No demo here", "The demo isn't available on this server.");
        }
    }

    private static ApiException notInDemo() {
        return new ApiException(HttpStatus.CONFLICT, "Not a demo account", "This is only available in the demo.");
    }
}
