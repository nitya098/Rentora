package com.rentora.privacy;

import com.rentora.audit.AuditLog;
import com.rentora.auth.AuthProperties;
import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.demo.Sandboxes;
import com.rentora.notify.Category;
import com.rentora.notify.Notice;
import com.rentora.notify.Notifier;
import com.rentora.user.SuspendedUsers;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Deletes an account at the user's request (DPDP Act 2023, s.12: right to erasure). See ADR 0015.
 *
 * <p>Two steps: the user asks for a code, which is emailed to them, and enters it. A stolen session alone
 * can't delete an account.
 *
 * <p>Deleting anonymises rather than removes the user row. Tenancy records are shared evidence that the other
 * party relies on (a signed-off inspection, a receipt, a settlement), and their fingerprints and record hashes
 * must stay verifiable, so those records stay, pointing at a "Deleted user" with no email or name. What is only
 * the user's own goes: notifications, preferences, agreement questions, sessions, login codes, pending email.
 *
 * <p>An account can't be deleted while a tenancy is being confirmed or is active: the other party would lose the
 * person they are dealing with. Draft tenancies are cancelled.
 */
@Service
public class AccountDeletion {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletion.class);

    static final Duration CODE_TTL = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;
    static final int REQUESTS_PER_HOUR = 3;
    private static final String INVALID_CODE = "That code is invalid or has expired. Request a new one.";

    private final JdbcClient jdbc;
    private final UserRepository users;
    private final StringRedisTemplate redis;
    private final RateLimiter rateLimiter;
    private final Notifier notifier;
    private final AuditLog audit;
    private final SuspendedUsers blocked;
    private final AuthProperties auth;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    private final Sandboxes sandboxes;


    public AccountDeletion(JdbcClient jdbc, UserRepository users, StringRedisTemplate redis, RateLimiter rateLimiter,
            Notifier notifier, AuditLog audit, SuspendedUsers blocked, AuthProperties auth, Clock clock, Sandboxes sandboxes) {

        this.sandboxes = sandboxes;
        this.jdbc = jdbc;
        this.users = users;
        this.redis = redis;
        this.rateLimiter = rateLimiter;
        this.notifier = notifier;
        this.audit = audit;
        this.blocked = blocked;
        this.auth = auth;
        this.clock = clock;
    }

    /** What deleting would do now: the tenancies that block it, and the drafts it would cancel. */
    public record Preview(boolean allowed, List<TenancyRef> blocking, List<TenancyRef> draftsToCancel) {
        Preview(List<TenancyRef> blocking, List<TenancyRef> draftsToCancel) {
            this(blocking.isEmpty(), blocking, draftsToCancel);
        }
    }

    public record TenancyRef(UUID tenancyId, String property, String status) {}

    @Transactional(readOnly = true)
    public Preview preview(UUID userId) {
        List<TenancyRef> tenancies = jdbc.sql("""
                SELECT t.id, p.nickname, t.status FROM tenancy_members m
                JOIN tenancies t ON t.id = m.tenancy_id JOIN properties p ON p.id = t.property_id
                WHERE m.user_id = ? AND t.status IN ('DRAFT', 'PENDING_CONFIRMATION', 'ACTIVE')
                ORDER BY t.created_at""")
                .param(userId)
                .query((rs, n) -> new TenancyRef(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)))
                .list();
        return new Preview(
                tenancies.stream().filter(t -> !t.status().equals("DRAFT")).toList(),
                tenancies.stream().filter(t -> t.status().equals("DRAFT")).toList());
    }

    /** Emails a confirmation code. Refuses up front if a tenancy blocks deletion. */
    @Transactional
    public void requestCode(UUID userId) {
        User user = load(userId);
        requireRealAccount(userId);
        requireAllowed(preview(userId));
        rateLimiter.check("account-delete:request:" + userId, REQUESTS_PER_HOUR, Duration.ofHours(1));
        String code = "%06d".formatted(random.nextInt(1_000_000));
        String key = key(userId);
        redis.opsForHash().putAll(key, Map.of("hash", hashOf(userId, code), "attempts", "0"));
        redis.expire(key, CODE_TTL);
        notifier.notify(new Notice(user.getEmail(), Category.ACCOUNT, code + " is your code to delete your Rentora account", """
                Someone (hopefully you) asked to delete your Rentora account.

                Your confirmation code is: %s

                It expires in %d minutes. Deleting can't be undone: your account, notifications and settings
                are erased, and you will be shown as "Deleted user" in past tenancies.

                If you didn't ask for this, ignore this email; your account stays as it is. Nobody can delete it
                without this code.
                """.formatted(code, CODE_TTL.toMinutes()), null, false, true));
    }

    /** Checks the code and deletes the account. The caller's sessions are gone afterwards. */
    @Transactional
    public void delete(UUID userId, String code) {
        String key = key(userId);
        Object stored = redis.opsForHash().get(key, "hash");
        if (stored == null) {
            throw invalidCode();
        }
        long attempts = redis.opsForHash().increment(key, "attempts", 1);
        if (attempts > MAX_ATTEMPTS) {
            redis.delete(key);
            throw invalidCode();
        }
        if (code == null || !Hashing.constantTimeEquals(stored.toString(), hashOf(userId, code.strip()))) {
            throw invalidCode();
        }
        User user = load(userId);
        Preview preview = preview(userId);
        requireAllowed(preview);

        Instant now = clock.instant();
        Timestamp at = Timestamp.from(now);
        String email = user.getEmail();
        String name = user.getDisplayName() == null || user.getDisplayName().isBlank() ? "A member" : user.getDisplayName();

        for (TenancyRef draft : preview.draftsToCancel()) {
            jdbc.sql("""
                    UPDATE tenancies SET status = 'CANCELLED', cancelled_at = ?, updated_at = ?, lock_version = lock_version + 1
                    WHERE id = ? AND status = 'DRAFT'""").params(at, at, draft.tenancyId()).update();
            audit.record(draft.tenancyId(), userId, "TENANCY_CANCELLED",
                    "The draft was cancelled because %s deleted their Rentora account".formatted(name));
        }
        List<UUID> memberOf = jdbc.sql("SELECT tenancy_id FROM tenancy_members WHERE user_id = ?").param(userId)
                .query(UUID.class).list();
        for (UUID tenancyId : memberOf) {
            audit.record(tenancyId, null, "MEMBER_DELETED_ACCOUNT",
                    "%s deleted their Rentora account. Their records in this tenancy are kept.".formatted(name));
        }

        jdbc.sql("UPDATE tenancy_invites SET revoked_at = ? WHERE created_by = ? AND accepted_at IS NULL AND revoked_at IS NULL")
                .params(at, userId).update();
        jdbc.sql("DELETE FROM notifications WHERE user_id = ?").param(userId).update();
        jdbc.sql("DELETE FROM notification_preferences WHERE user_id = ?").param(userId).update();
        jdbc.sql("DELETE FROM agreement_questions WHERE asked_by = ?").param(userId).update();
        jdbc.sql("DELETE FROM refresh_tokens WHERE user_id = ?").param(userId).update();
        jdbc.sql("DELETE FROM login_challenges WHERE email = ?").param(email).update();
        jdbc.sql("DELETE FROM outbox_emails WHERE recipient = ? AND status = 'PENDING'").param(email).update();

        // The last email to the address; sensitive, so its body is wiped once sent.
        notifier.notify(new Notice(email, Category.ACCOUNT, "Your Rentora account has been deleted", """
                Your Rentora account has been deleted, as you asked.

                Your email address, name, notifications and settings have been erased. Records you shared with
                others in a tenancy (inspections, payments, receipts) are kept for them, shown as "Deleted user".

                You can create a new account with this email at any time.
                """, null, false, true));

        user.anonymise(now);
        users.saveAndFlush(user);
        redis.delete(key);
        log.info("Account {} deleted at the user's request", userId);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                blocked.reload(); // refuse its access tokens on this instance at once
            }
        });
    }

    /** Demo accounts are deleted with their sandbox; their code would go to an address nobody can read. */
    private void requireRealAccount(UUID userId) {
        if (sandboxes.isSandboxUser(userId)) {
            throw new ApiException(HttpStatus.CONFLICT, "Not in the demo",
                    "Demo accounts are deleted with the demo. Use \"End demo\" in the demo bar to delete everything now.");
        }
    }

    private User load(UUID userId) {
        return users.findById(userId).filter(u -> !u.isDeleted()).orElseThrow(() -> new ApiException(
                HttpStatus.UNAUTHORIZED, "Session expired", "Your session has expired. Please log in again."));
    }

    private static void requireAllowed(Preview preview) {
        if (!preview.allowed()) {
            throw new ApiException(HttpStatus.CONFLICT, "Tenancy in progress",
                    "You can't delete your account while a tenancy is being confirmed or is active (%s). End or cancel it first."
                            .formatted(String.join(", ", preview.blocking().stream().map(TenancyRef::property).toList())));
        }
    }

    private String key(UUID userId) {
        return "account-delete:" + userId;
    }

    private String hashOf(UUID userId, String code) {
        return Hashing.hmacSha256Hex(auth.otpPepper(), "delete:" + userId + ":" + code);
    }

    private static ApiException invalidCode() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid code", INVALID_CODE);
    }
}
