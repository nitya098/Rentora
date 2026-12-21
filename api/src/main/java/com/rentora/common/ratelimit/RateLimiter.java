package com.rentora.common.ratelimit;

import com.rentora.common.web.ApiException;
import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Fixed-window rate limiter backed by Redis, so limits hold across several API instances.
 *
 * <p>The counter increment and its expiry are set in one Lua script. Doing them as two separate commands
 * could leave a counter with no expiry if the app crashed in between, blocking that key forever.
 */
@Component
public class RateLimiter {

    private static final RedisScript<List> INCREMENT_WITH_TTL = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return {count, redis.call('PTTL', KEYS[1])}
            """, List.class);

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * Counts one hit for {@code key} and throws a 429 {@link ApiException} once more than {@code limit}
     * hits happen within {@code window}.
     */
    public void check(String key, int limit, Duration window) {
        List<?> result = redis.execute(
                INCREMENT_WITH_TTL, List.of("ratelimit:" + key), String.valueOf(window.toMillis()));
        long count = ((Number) result.get(0)).longValue();
        if (count > limit) {
            long ttlMillis = ((Number) result.get(1)).longValue();
            Duration retryAfter = Duration.ofMillis(Math.max(ttlMillis, 1000));
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many requests",
                    "Too many attempts. Please wait " + Math.max(1, retryAfter.toMinutes()) + " minute(s) and try again.",
                    retryAfter);
        }
    }
}
