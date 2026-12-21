package com.rentora.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HashingTest {

    @Test
    void sha256MatchesKnownVector() {
        assertThat(Hashing.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void hmacDependsOnKey() {
        String a = Hashing.hmacSha256Hex("key-one", "asha@example.com:123456");
        String b = Hashing.hmacSha256Hex("key-two", "asha@example.com:123456");
        assertThat(a).hasSize(64).isNotEqualTo(b);
    }

    @Test
    void constantTimeEqualsComparesContent() {
        assertThat(Hashing.constantTimeEquals("abc", "abc")).isTrue();
        assertThat(Hashing.constantTimeEquals("abc", "abd")).isFalse();
    }
}
