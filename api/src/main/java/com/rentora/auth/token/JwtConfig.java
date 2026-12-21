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
        DevSecrets.requireRealSecret("RENTORA_JWT_SECRET", auth.jwtSecret(), app.environment());
        DevSecrets.requireRealSecret("RENTORA_OTP_PEPPER", auth.otpPepper(), app.environment());
    }
}
