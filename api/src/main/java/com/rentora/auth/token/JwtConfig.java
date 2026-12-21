package com.rentora.auth.token;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.rentora.auth.AuthProperties;
import com.rentora.config.RentoraProperties;
import java.nio.charset.StandardCharsets;
import java.util.Set;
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

    /** Environments where the dev-only default secrets in application.yml are acceptable. */
    private static final Set<String> DEV_ENVIRONMENTS = Set.of("local", "test", "docker");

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
    JwtDecoder jwtDecoder(SecretKey jwtSigningKey, AuthProperties auth) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Checks expiry and not-before (with a small clock skew) and that we issued the token.
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(auth.issuer()));
        return decoder;
    }

    /** Fails startup rather than run a deployed environment with secrets that are public on GitHub. */
    static void refuseDevSecretsOutsideDev(AuthProperties auth, RentoraProperties app) {
        boolean usesDevSecret = auth.jwtSecret().startsWith("dev-only") || auth.otpPepper().startsWith("dev-only");
        if (usesDevSecret && !DEV_ENVIRONMENTS.contains(app.environment())) {
            throw new IllegalStateException("Environment '" + app.environment()
                    + "' is using dev-only auth secrets. Set RENTORA_JWT_SECRET and RENTORA_OTP_PEPPER.");
        }
    }
}
