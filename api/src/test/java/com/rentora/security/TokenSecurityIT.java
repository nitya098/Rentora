package com.rentora.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.rentora.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.ResultActions;

/** Forged, altered, expired and foreign access tokens are all refused; the metrics endpoint needs its own token. */
class TokenSecurityIT extends IntegrationTest {

    @Autowired
    private JwtEncoder encoder;

    @Test
    void onlyGenuineCurrentTokensAreAccepted() throws Exception {
        TestUser user = newUser("Asha Rao");
        me(user.token()).andExpect(status().isOk());

        String[] parts = user.token().split("\\.");
        // Payload changed (e.g. to another user's ID) without re-signing.
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replaceAll("\"sub\":\"[^\"]+\"", "\"sub\":\"" + UUID.randomUUID() + "\"");
        me(parts[0] + "." + b64(payload) + "." + parts[2]).andExpect(status().isUnauthorized());
        // Unsigned ("alg": "none").
        me(b64("{\"alg\":\"none\"}") + "." + parts[1] + ".").andExpect(status().isUnauthorized());
        // Signature stripped or garbage.
        me(parts[0] + "." + parts[1] + ".").andExpect(status().isUnauthorized());
        me("not-a-jwt").andExpect(status().isUnauthorized());

        String subject = subjectOf(user.token());
        // Signed with someone else's key.
        JwtEncoder foreign = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec("an-attacker-chosen-secret-0123456789abcdef".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        me(sign(foreign, subject, "rentora", Instant.now().plusSeconds(600))).andExpect(status().isUnauthorized());
        // Our key, but expired, or issued for another service.
        me(sign(encoder, subject, "rentora", Instant.now().minusSeconds(120))).andExpect(status().isUnauthorized());
        me(sign(encoder, subject, "someone-else", Instant.now().plusSeconds(600))).andExpect(status().isUnauthorized());
        // Control: a correctly signed token works.
        me(sign(encoder, subject, "rentora", Instant.now().plusSeconds(600))).andExpect(status().isOk());
    }

    @Test
    void metricsNeedTheirOwnToken() throws Exception {
        TestUser user = newUser("Curious User");
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization", user.bearer())).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization", "Bearer " + METRICS_TOKEN + "x")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/prometheus").header("Authorization", "Bearer " + METRICS_TOKEN))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.containsString("rentora_logins_total{")))
                .andExpect(content().string(Matchers.containsString("http_server_requests_seconds_count{")))
                .andExpect(content().string(Matchers.containsString("jvm_memory_used_bytes")));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/v1/me").header("Authorization", "Bearer " + token));
    }

    private static String sign(JwtEncoder encoder, String subject, String issuer, Instant expires) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(subject).issuedAt(expires.minusSeconds(900))
                .expiresAt(expires).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private static String subjectOf(String token) {
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        return payload.replaceAll(".*\"sub\":\"([^\"]+)\".*", "$1");
    }

    private static String b64(String s) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }
}
