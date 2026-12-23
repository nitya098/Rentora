package com.rentora.admin;

import com.rentora.admin.AdminViews.ActionRow;
import com.rentora.admin.AdminViews.Agreements;
import com.rentora.admin.AdminViews.Component;
import com.rentora.admin.AdminViews.DailyCount;
import com.rentora.admin.AdminViews.Overview;
import com.rentora.admin.AdminViews.Payments;
import com.rentora.admin.AdminViews.SystemStatus;
import com.rentora.admin.AdminViews.UserPage;
import com.rentora.admin.AdminViews.UserRow;
import com.rentora.admin.AdminViews.Users;
import com.rentora.ai.AiProperties;
import com.rentora.auth.token.RefreshTokenService;
import com.rentora.common.web.ApiException;
import com.rentora.config.AdminProperties;
import com.rentora.config.RentoraProperties;
import com.rentora.rent.gateway.PaymentProperties;
import com.rentora.storage.StorageProperties;
import com.rentora.user.SuspendedUsers;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.lang.management.ManagementFactory;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Platform administration. Administrators are configured by email ({@code RENTORA_ADMIN_EMAILS}). They see
 * counts and system state and can suspend accounts; they can't open anyone's tenancy, photos or agreement.
 * Every action is recorded in an append-only log.
 */
@Service
public class AdminService {

    static final int MAX_PAGE_SIZE = 100;

    private final AdminProperties admin;
    private final UserRepository users;
    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;
    private final RefreshTokenService refreshTokens;
    private final SuspendedUsers suspended;
    private final RentoraProperties app;
    private final StorageProperties storage;
    private final PaymentProperties payments;
    private final AiProperties ai;
    private final Clock clock;
    private final boolean jobsEnabled;
    private final String version;

    public AdminService(AdminProperties admin, UserRepository users, JdbcClient jdbc, StringRedisTemplate redis,
            RefreshTokenService refreshTokens, SuspendedUsers suspended, RentoraProperties app, StorageProperties storage,
            PaymentProperties payments, AiProperties ai, Clock clock, @Value("${rentora.jobs.enabled:true}") boolean jobsEnabled,
            ObjectProvider<BuildProperties> build) {
        this.admin = admin;
        this.users = users;
        this.jdbc = jdbc;
        this.redis = redis;
        this.refreshTokens = refreshTokens;
        this.suspended = suspended;
        this.app = app;
        this.storage = storage;
        this.payments = payments;
        this.ai = ai;
        this.clock = clock;
        this.jobsEnabled = jobsEnabled;
        // The same build version as /api/v1/meta ("dev" when run from an IDE without build info).
        BuildProperties info = build.getIfAvailable();
        this.version = info != null ? info.getVersion() : "dev";
    }

    /** The signed-in user if they're an administrator; otherwise 404, so the admin API's existence isn't revealed. */
    @Transactional(readOnly = true)
    public User requireAdmin(UUID userId) {
        User user = users.findById(userId).orElseThrow(AdminService::notFound);
        if (!admin.isAdmin(user.getEmail()) || user.isSuspended()) {
            throw notFound();
        }
        return user;
    }

    public boolean isAdmin(User user) {
        return admin.isAdmin(user.getEmail());
    }

    @Transactional(readOnly = true)
    public Overview overview(UUID adminId) {
        requireAdmin(adminId);
        Timestamp since = Timestamp.from(clock.instant().minus(Duration.ofDays(30)));
        Users userCounts = jdbc.sql("""
                SELECT count(*), count(*) FILTER (WHERE last_login_at >= ?), count(*) FILTER (WHERE created_at >= ?),
                       count(*) FILTER (WHERE suspended_at IS NOT NULL)
                FROM users WHERE sandbox_id IS NULL""").params(since, since)
                .query((rs, n) -> new Users(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4))).single();
        Payments paymentCounts = jdbc.sql("""
                SELECT count(*) FILTER (WHERE status IN ('CAPTURED', 'CONFIRMED') AND settled_at >= ?),
                       coalesce(sum(amount_paise) FILTER (WHERE status IN ('CAPTURED', 'CONFIRMED') AND settled_at >= ?), 0),
                       count(*) FILTER (WHERE status = 'CREATED' AND created_at < ?),
                       count(*) FILTER (WHERE status = 'PENDING_CONFIRMATION')
                FROM payments WHERE tenancy_id IN (SELECT id FROM tenancies WHERE sandbox_id IS NULL)""").params(since, since, Timestamp.from(clock.instant().minus(payments.reconcileAfter())))
                .query((rs, n) -> new Payments(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4),
                        count("SELECT count(*) FROM gateway_events WHERE received_at >= ?", since)))
                .single();
        Agreements agreements = new Agreements(
                count("SELECT count(*) FROM agreement_documents WHERE tenancy_id IN " + REAL_TENANCIES),
                count("SELECT count(*) FROM agreement_analyses a JOIN agreement_documents d ON d.id = a.document_id "
                        + "WHERE d.tenancy_id IN " + REAL_TENANCIES),
                count("SELECT count(*) FROM agreement_analyses a JOIN agreement_documents d ON d.id = a.document_id "
                        + "WHERE a.engine = 'ai' AND d.tenancy_id IN " + REAL_TENANCIES),
                count("SELECT count(*) FROM agreement_questions q JOIN agreement_documents d ON d.id = q.document_id "
                        + "WHERE d.tenancy_id IN " + REAL_TENANCIES),
                count("SELECT coalesce(sum(prompt_tokens + completion_tokens), 0) FROM agreement_analyses WHERE created_at >= ?", since));
        List<DailyCount> signups = jdbc.sql("""
                SELECT d::date, count(u.id) FROM generate_series(?::date - 13, ?::date, interval '1 day') d
                LEFT JOIN users u ON (u.created_at AT TIME ZONE 'Asia/Kolkata')::date = d::date AND u.sandbox_id IS NULL
                GROUP BY d ORDER BY d""")
                .params(today(), today())
                .query((rs, n) -> new DailyCount(rs.getDate(1).toLocalDate(), rs.getLong(2))).list();
        return new Overview(userCounts, byStatus("tenancies"), byStatus("inspections"), paymentCounts, byStatus("repair_tickets"),
                byStatus("settlements"), agreements, signups);
    }

    public SystemStatus system(UUID adminId) {
        requireAdmin(adminId);
        Component database = timed(() -> {
            String v = jdbc.sql("SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1")
                    .query(String.class).single();
            return "schema V" + v;
        });
        Component redisStatus = timed(() -> {
            String pong = redis.execute((RedisCallback<String>) c -> c.ping());
            return "PONG".equalsIgnoreCase(pong) ? "ok" : "unexpected reply";
        });
        String aiMode = ai.provider() == AiProperties.Provider.NONE ? "Built-in reader only"
                : ai.providerName() + " (" + ai.model() + ")";
        return new SystemStatus(app.environment(), version,
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()), database, redisStatus,
                database.up() ? database.detail().replace("schema V", "") : null,
                storage.type().toString().toLowerCase(Locale.ROOT), payments.gateway().name(), aiMode, jobsEnabled,
                !admin.metricsToken().isBlank(), outbox());
    }

    @Transactional(readOnly = true)
    public UserPage users(UUID adminId, String query, int page, int size) {
        requireAdmin(adminId);
        int limit = Math.clamp(size, 1, MAX_PAGE_SIZE);
        int offset = Math.max(page, 0) * limit;
        String like = query == null || query.isBlank() ? "%" : "%" + query.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        // Demo sandbox accounts are fictional and short-lived: not listed (ADR 0018).
        long total = jdbc.sql("SELECT count(*) FROM users WHERE sandbox_id IS NULL AND (lower(email) LIKE ? OR lower(coalesce(display_name, '')) LIKE ?)")
                .params(like, like).query(Long.class).single();
        List<UserRow> rows = jdbc.sql("""
                SELECT u.id, u.email, u.display_name, u.created_at, u.last_login_at, u.suspended_at, u.suspended_reason,
                       (SELECT count(*) FROM tenancy_members m WHERE m.user_id = u.id)
                FROM users u WHERE u.sandbox_id IS NULL AND (lower(u.email) LIKE ? OR lower(coalesce(u.display_name, '')) LIKE ?)
                ORDER BY u.created_at DESC, u.id LIMIT ? OFFSET ?""")
                .params(like, like, limit, offset)
                .query((rs, n) -> new UserRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getTimestamp(4).toInstant(), instant(rs.getTimestamp(5)), rs.getLong(8), admin.isAdmin(rs.getString(2)),
                        instant(rs.getTimestamp(6)), rs.getString(7)))
                .list();
        return new UserPage(rows, Math.max(page, 0), limit, total);
    }

    @Transactional
    public UserRow suspend(UUID adminId, UUID userId, String reason) {
        User actor = requireAdmin(adminId);
        User target = users.findById(userId).filter(u -> u.getSandboxId() == null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such user", "That user doesn't exist."));
        if (admin.isAdmin(target.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "Administrator", "Administrators can't be suspended here. Remove them from RENTORA_ADMIN_EMAILS first.");
        }
        if (target.isSuspended()) {
            throw new ApiException(HttpStatus.CONFLICT, "Already suspended", "This account is already suspended.");
        }
        Instant now = clock.instant();
        target.suspend(reason.strip(), now);
        users.flush();
        int sessions = refreshTokens.revokeAll(userId);
        record(actor.getId(), "USER_SUSPENDED", userId, reason.strip() + " (" + sessions + " session(s) ended)", now);
        suspended.reload();
        return row(target);
    }

    @Transactional
    public UserRow restore(UUID adminId, UUID userId) {
        User actor = requireAdmin(adminId);
        User target = users.findById(userId).filter(u -> u.getSandboxId() == null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No such user", "That user doesn't exist."));
        if (!target.isSuspended()) {
            throw new ApiException(HttpStatus.CONFLICT, "Not suspended", "This account isn't suspended.");
        }
        Instant now = clock.instant();
        target.restore(now);
        users.flush();
        record(actor.getId(), "USER_RESTORED", userId, "Account restored", now);
        suspended.reload();
        return row(target);
    }

    @Transactional(readOnly = true)
    public List<ActionRow> actions(UUID adminId) {
        requireAdmin(adminId);
        return jdbc.sql("""
                SELECT a.id, au.email, a.action, tu.email, a.detail, a.created_at FROM admin_actions a
                JOIN users au ON au.id = a.admin_id LEFT JOIN users tu ON tu.id = a.target_user_id
                ORDER BY a.created_at DESC, a.id LIMIT 100""")
                .query((rs, n) -> new ActionRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getTimestamp(6).toInstant()))
                .list();
    }

    private AdminViews.Outbox outbox() {
        return jdbc.sql("""
                SELECT count(*) FILTER (WHERE status = 'PENDING'), count(*) FILTER (WHERE status = 'DEAD'),
                       count(*) FILTER (WHERE status = 'SENT' AND sent_at >= ?), min(created_at) FILTER (WHERE status = 'PENDING')
                FROM outbox_emails""")
                .param(Timestamp.from(clock.instant().minus(Duration.ofDays(1))))
                .query((rs, n) -> new AdminViews.Outbox(rs.getLong(1), rs.getLong(2), rs.getLong(3), instant(rs.getTimestamp(4))))
                .single();
    }

    // ---- helpers ----

    private void record(UUID adminId, String action, UUID target, String detail, Instant now) {
        jdbc.sql("INSERT INTO admin_actions (id, admin_id, action, target_user_id, detail, created_at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(UUID.randomUUID(), adminId, action, target, detail.length() > 500 ? detail.substring(0, 500) : detail,
                        Timestamp.from(now))
                .update();
    }

    private UserRow row(User u) {
        long tenancies = count("SELECT count(*) FROM tenancy_members WHERE user_id = ?", u.getId());
        return new UserRow(u.getId(), u.getEmail(), u.getDisplayName(), u.getCreatedAt(), u.getLastLoginAt(), tenancies,
                admin.isAdmin(u.getEmail()), u.getSuspendedAt(), u.getSuspendedReason());
    }

    /** Table names here are constants from this class, never user input. */
    /** Real (non-demo) tenancies: the statistics leave demo sandboxes out (ADR 0018). */
    static final String REAL_TENANCIES = "(SELECT id FROM tenancies WHERE sandbox_id IS NULL)";

    private Map<String, Long> byStatus(String table) {
        Map<String, Long> out = new LinkedHashMap<>();
        String real = table.equals("tenancies") ? "sandbox_id IS NULL" : "tenancy_id IN " + REAL_TENANCIES;
        jdbc.sql("SELECT status, count(*) FROM " + table + " WHERE " + real + " GROUP BY status ORDER BY status")
                .query((rs, n) -> out.put(rs.getString(1), rs.getLong(2))).list();
        return out;
    }

    private long count(String sql, Object... params) {
        return jdbc.sql(sql).params(params).query(Long.class).single();
    }

    private Component timed(Supplier<String> check) {
        long start = System.nanoTime();
        try {
            String detail = check.get();
            return new Component(true, (System.nanoTime() - start) / 1_000_000, detail);
        } catch (RuntimeException e) {
            return new Component(false, (System.nanoTime() - start) / 1_000_000, e.getClass().getSimpleName());
        }
    }

    private LocalDate today() {
        return clock.instant().atZone(ZoneId.of("Asia/Kolkata")).toLocalDate();
    }

    private static Instant instant(Timestamp t) {
        return t == null ? null : t.toInstant();
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Not found", "We couldn't find that.");
    }
}
