package com.rentora.auth.otp;

import com.rentora.auth.AuthProperties;
import com.rentora.common.ratelimit.RateLimiter;
import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.monitoring.RentoraMetrics;
import com.rentora.user.User;
import com.rentora.user.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues and checks one-time login codes. See ADR 0004. */
@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    /** One message for every failure, so a caller can't tell "wrong code" from "expired" or "no such email". */
    private static final String INVALID_CODE = "That code is invalid or has expired. Request a new one.";

    private final LoginChallengeRepository challenges;
    private final UserRepository users;
    private final LoginCodeMailer mailer;
    private final RateLimiter rateLimiter;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final RentoraMetrics metrics;

    public OtpService(
            LoginChallengeRepository challenges,
            UserRepository users,
            LoginCodeMailer mailer,
            RateLimiter rateLimiter,
            AuthProperties properties,
            Clock clock,
            RentoraMetrics metrics) {
        this.metrics = metrics;
        this.challenges = challenges;
        this.users = users;
        this.mailer = mailer;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public void requestCode(String rawEmail, String clientIp) {
        String email = User.normalizeEmail(rawEmail);
        AuthProperties.Otp otp = properties.otp();
        // Hash the email in the Redis key so the cache holds no personal data.
        rateLimiter.check("otp:request:email:" + Hashing.sha256Hex(email), otp.requestsPerEmail(), otp.window());
        rateLimiter.check("otp:request:ip:" + clientIp, otp.requestsPerIp(), otp.window());

        if (email.endsWith(".invalid")) {
            // The reserved .invalid domain (RFC 2606): demo sandbox and deleted accounts live there. Nobody can
            // receive mail at it, so nobody can sign in as one of them. Same response as for anyone else.
            log.info("Login code not sent: reserved .invalid address");
            return;
        }
        Instant now = clock.instant();
        challenges.invalidateOpenChallenges(email, now);
        if (users.findByEmail(email).map(User::isSuspended).orElse(false)) {
            // Same response as for anyone else, so suspension can't be probed; just no code.
            log.info("Login code not sent: account suspended");
            return;
        }

        String code = "%06d".formatted(random.nextInt(1_000_000));
        challenges.save(new LoginChallenge(email, hashOf(email, code), now.plus(otp.ttl()), clientIp, now));

        try {
            mailer.sendLoginCode(email, code, otp.ttl());
        } catch (MailException e) {
            log.error("Could not send login code email", e);
            // The exception rolls back the transaction, so no unusable challenge is left behind.
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Email unavailable", "We couldn't send the email. Please try again shortly.");
        }
    }

    /**
     * Checks a code and returns the user, creating the account on first login.
     *
     * <p>{@code noRollbackFor} matters: a wrong guess throws, but the failed-attempt count must still be saved.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public VerifiedLogin verifyCode(String rawEmail, String code, String clientIp) {
        AuthProperties.Otp otp = properties.otp();
        rateLimiter.check("otp:verify:ip:" + clientIp, otp.verificationsPerIp(), otp.window());

        String email = User.normalizeEmail(rawEmail);
        Instant now = clock.instant();
        LoginChallenge challenge = challenges
                .findFirstByEmailAndConsumedAtIsNullAndInvalidatedAtIsNullOrderByCreatedAtDesc(email)
                .filter(c -> c.isUsable(now, otp.maxAttempts()))
                .orElseThrow(OtpService::invalidCode);

        if (!Hashing.constantTimeEquals(challenge.getCodeHash(), hashOf(email, code))) {
            challenge.recordFailedAttempt();
            metrics.login("wrong_code");
            throw invalidCode();
        }
        challenge.consume(now);

        boolean isNewUser = false;
        User user = users.findByEmail(email).orElse(null);
        if (user != null && user.isSuspended()) {
            metrics.login("suspended");
            throw new ApiException(HttpStatus.FORBIDDEN, "Account suspended",
                    "This account has been suspended. Contact support if you think this is a mistake.");
        }
        if (user == null) {
            user = users.save(new User(email, now));
            isNewUser = true;
        }
        user.recordLogin(now);
        metrics.login("success");
        return new VerifiedLogin(user, isNewUser);
    }

    private String hashOf(String email, String code) {
        return Hashing.hmacSha256Hex(properties.otpPepper(), email + ":" + code);
    }

    private static ApiException invalidCode() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "Invalid code", INVALID_CODE);
    }

    public record VerifiedLogin(User user, boolean isNewUser) {}
}
