package com.rentora.storage;

import com.rentora.common.security.Hashing;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Builds and checks expiring photo links. Browsers can't attach our Bearer token to an {@code <img>}
 * request, so the API hands out URLs carrying an expiry and an HMAC signature instead. A leaked URL stops
 * working after {@link StorageProperties#linkTtl()}, and it can't be altered to point at another photo.
 */
@Component
public class SignedPhotoLinks {

    private final StorageProperties properties;
    private final Clock clock;

    public SignedPhotoLinks(StorageProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Relative URL; the web app prefixes the API's base URL. */
    public String urlFor(UUID photoId) {
        // Round expiry to the minute so repeated page loads reuse the same URL and the browser cache.
        long expires = clock.instant().plus(properties.linkTtl()).getEpochSecond() / 60 * 60 + 60;
        return "/api/v1/photos/" + photoId + "?expires=" + expires + "&signature=" + sign(photoId, expires);
    }

    public boolean isValid(UUID photoId, long expires, String signature) {
        if (signature == null || Instant.ofEpochSecond(expires).isBefore(clock.instant())) {
            return false;
        }
        return Hashing.constantTimeEquals(sign(photoId, expires), signature);
    }

    private String sign(UUID photoId, long expires) {
        return Hashing.hmacSha256Hex(properties.signingKey(), photoId + ":" + expires);
    }
}
