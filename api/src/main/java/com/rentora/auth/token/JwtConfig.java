package com.rentora.auth.token;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.rentora.auth.AuthProperties;
import com.rentora.common.security.DevSecrets;
import com.rentora.config.RentoraProperties;
import com.rentora.user.SuspendedUsers;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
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
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, AuthProperties auth, SuspendedUsers suspended) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Checks expiry and not-before (with a small clock skew) and that we issued the token.
        // Also refuses tokens of suspended accounts (ADR 0013).
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(auth.issuer()), notSuspended(suspended)));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> notSuspended(SuspendedUsers suspended) {
        OAuth2Error error = new OAuth2Error("invalid_token", "Account suspended", null);
        return jwt -> {
            try {
                return suspended.isSuspended(UUID.fromString(jwt.getSubject()))
                        ? OAuth2TokenValidatorResult.failure(error)
                        : OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException | NullPointerException e) {
                return OAuth2TokenValidatorResult.failure(error);
            }
        };
    }

    /** Fails startup rather than run a deployed environment with secrets that are public on GitHub. */
    static void refuseDevSecretsOutsideDev(AuthProperties auth, RentoraProperties app) {
        DevSecrets.requireRealSecret("RENTORA_JWT_SECRET", auth.jwtSecret(), app.environment());
        DevSecrets.requireRealSecret("RENTORA_OTP_PEPPER", auth.otpPepper(), app.environment());
    }
}
