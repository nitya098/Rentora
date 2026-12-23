package com.rentora.auth.token;

import com.rentora.auth.AuthProperties;
import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.user.SuspendedUsers;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues, rotates and revokes refresh tokens (ADR 0004). */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /**
     * How long a just-rotated token is still honoured. Covers two refreshes racing from one browser and a
     * reload that dropped the response with the new cookie; a stolen token replayed later still revokes
     * the whole session.
     */
    static final Duration REUSE_GRACE = Duration.ofSeconds(30);

    private final RefreshTokenRepository tokens;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    private final SuspendedUsers suspended;

    public RefreshTokenService(RefreshTokenRepository tokens, AuthProperties properties, Clock clock,
            SuspendedUsers suspended) {
        this.suspended = suspended;
        this.tokens = tokens;
        this.properties = properties;
        this.clock = clock;
    }

    /** Starts a new token family; called after a successful login. */
    @Transactional
    public IssuedRefreshToken startSession(UUID userId, String userAgent, String ip) {
        return issue(userId, UUID.randomUUID(), userAgent, ip, clock.instant());
    }

    /**
     * Swaps a valid refresh token for a new one in the same family.
     *
     * <p>Within {@link #REUSE_GRACE} of a rotation, the previous token still works (see there). After that,
     * if the token was already rotated or revoked, someone is replaying an old copy: revoke the whole
     * family so both the attacker and the real user must log in again. {@code noRollbackFor} keeps that
     * revocation even though we then throw.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedRefreshToken rotate(String rawToken, String userAgent, String ip) {
        Instant now = clock.instant();
        RefreshToken current = tokens.findByTokenHash(Hashing.sha256Hex(rawToken))
                .orElseThrow(RefreshTokenService::sessionExpired);
        if (suspended.isSuspended(current.getUserId())) {
            tokens.revokeFamily(current.getFamilyId(), now);
            throw sessionExpired();
        }

        if (current.wasJustReplaced(now, REUSE_GRACE)) {
            // Benign race: issue another token in the same family instead of logging the user out.
            return issue(current.getUserId(), current.getFamilyId(), userAgent, ip, now);
        }
        if (current.isRetired()) {
            int revoked = tokens.revokeFamily(current.getFamilyId(), now);
            log.warn("Refresh token reuse detected for user {}; revoked {} token(s) in family {}",
                    current.getUserId(), revoked, current.getFamilyId());
            throw sessionExpired();
        }
        if (current.isExpired(now)) {
            throw sessionExpired();
        }

        IssuedRefreshToken next = issue(current.getUserId(), current.getFamilyId(), userAgent, ip, now);
        current.markReplacedBy(next.id(), now);
        return next;
    }

    /** Ends every session of a user (used when an account is suspended). */
    @Transactional
    public int revokeAll(UUID userId) {
        return tokens.revokeAllForUser(userId, clock.instant());
    }

    /** Logs out this device by revoking its token family. Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        tokens.findByTokenHash(Hashing.sha256Hex(rawToken))
                .ifPresent(token -> tokens.revokeFamily(token.getFamilyId(), clock.instant()));
    }

    private IssuedRefreshToken issue(UUID userId, UUID familyId, String userAgent, String ip, Instant now) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        RefreshToken saved = tokens.save(new RefreshToken(
                userId,
                familyId,
                Hashing.sha256Hex(raw),
                now.plus(properties.refreshTokenTtl()),
                truncate(userAgent, 255),
                truncate(ip, 45),
                now));
        return new IssuedRefreshToken(saved.getId(), userId, raw);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static ApiException sessionExpired() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Session expired", "Your session has expired. Please log in again.");
    }

    /** {@code value} is the raw token for the cookie; it is never stored. */
    public record IssuedRefreshToken(UUID id, UUID userId, String value) {}
}
