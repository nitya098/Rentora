package com.rentora.auth.token;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.rentora.auth.AuthProperties;
import com.rentora.common.security.DevSecrets;
import com.rentora.config.RentoraProperties;
import java.nio.charset.StandardCharsets;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Signs and verifies access tokens with HS256 (ADR 0004). */
@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    @Bean
    SecretKey jwtSigningKey(AuthProperties auth, RentoraProperties app) {
        refuseDevSecretsOutsideDev(auth, app);
        return new SecretKeySpec(auth.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, AuthProperties auth, com.rentora.user.SuspendedUsers suspended) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Checks expiry and not-before (with a small clock skew) and that we issued the token.
        // Also refuses tokens of suspended accounts (ADR 0013).
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(auth.issuer()), notSuspended(suspended)));
        return decoder;
    }

    static org.springframework.security.oauth2.core.OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> notSuspended(
            com.rentora.user.SuspendedUsers suspended) {
        org.springframework.security.oauth2.core.OAuth2Error error =
                new org.springframework.security.oauth2.core.OAuth2Error("invalid_token", "Account suspended", null);
        return jwt -> {
            try {
                return suspended.isSuspended(java.util.UUID.fromString(jwt.getSubject()))
                        ? org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(error)
                        : org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException e) {
                return org.springframework.security.oauth2.core.OAuth2TokenValidatorResult.failure(error);
            }
        };
    }

    /** Fails startup rather than run a deployed environment with secrets that are public on GitHub. */
    static void refuseDevSecretsOutsideDev(AuthProperties auth, RentoraProperties app) {
        DevSecrets.requireRealSecret("RENTORA_JWT_SECRET", auth.jwtSecret(), app.environment());
        DevSecrets.requireRealSecret("RENTORA_OTP_PEPPER", auth.otpPepper(), app.environment());
    }
}
