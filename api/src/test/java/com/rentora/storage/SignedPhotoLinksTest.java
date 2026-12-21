package com.rentora.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class SignedPhotoLinksTest {

    private static final Pattern URL = Pattern.compile("/api/v1/photos/([0-9a-f-]+)\\?expires=(\\d+)&signature=([0-9a-f]{64})");
    private final Instant now = Instant.parse("2026-12-21T10:00:00Z");
    private final StorageProperties properties = new StorageProperties(StorageProperties.Type.FILESYSTEM,
            "test-signing-key-0123456789abcdef0123456789", Duration.ofMinutes(15),
            new StorageProperties.FileSystem("/tmp"), new StorageProperties.S3(null, null, null, null, null));

    private SignedPhotoLinks at(Instant instant) {
        return new SignedPhotoLinks(properties, Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void validLinkWorksUntilItExpires() {
        UUID photo = UUID.randomUUID();
        Matcher m = parse(at(now).urlFor(photo));
        long expires = Long.parseLong(m.group(2));

        assertThat(at(now).isValid(photo, expires, m.group(3))).isTrue();
        assertThat(at(now.plus(Duration.ofMinutes(14))).isValid(photo, expires, m.group(3))).isTrue();
        assertThat(at(now.plus(Duration.ofMinutes(17))).isValid(photo, expires, m.group(3))).isFalse();
    }

    @Test
    void signatureCannotBeMovedToAnotherPhotoOrExtended() {
        UUID photo = UUID.randomUUID();
        Matcher m = parse(at(now).urlFor(photo));
        long expires = Long.parseLong(m.group(2));

        assertThat(at(now).isValid(UUID.randomUUID(), expires, m.group(3))).isFalse();
        assertThat(at(now).isValid(photo, expires + 3600, m.group(3))).isFalse();
        assertThat(at(now).isValid(photo, expires, null)).isFalse();
    }

    private static Matcher parse(String url) {
        Matcher m = URL.matcher(url);
        assertThat(m.matches()).as(url).isTrue();
        return m;
    }
}
