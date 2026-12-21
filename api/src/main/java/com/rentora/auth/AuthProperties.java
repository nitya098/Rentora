package com.rentora.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Authentication settings bound from {@code rentora.auth.*}. See ADR 0004 for the reasoning.
 *
 * @param jwtSecret HMAC key for signing access tokens; at least 32 characters (256 bits)
 * @param otpPepper HMAC key for hashing login codes; kept outside the database
 */
@Validated
@ConfigurationProperties(prefix = "rentora.auth")
public record AuthProperties(
        @NotBlank @Size(min = 32) String jwtSecret,
        @NotBlank @Size(min = 32) String otpPepper,
        @NotBlank String issuer,
        @NotNull Duration accessTokenTtl,
        @NotNull Duration refreshTokenTtl,
        @Valid @NotNull Otp otp,
        @Valid @NotNull Cookie cookie,
        @NotBlank String mailFrom) {

    /**
     * @param ttl how long a code stays valid
     * @param maxAttempts wrong guesses allowed per code
     * @param requestsPerEmail codes that can be requested for one email per {@code window}
     * @param requestsPerIp codes that can be requested from one IP per {@code window}
     * @param verificationsPerIp verification attempts from one IP per {@code window}
     */
    public record Otp(
            @NotNull Duration ttl,
            @Min(1) int maxAttempts,
            @NotNull Duration window,
            @Min(1) int requestsPerEmail,
            @Min(1) int requestsPerIp,
            @Min(1) int verificationsPerIp) {}

    /**
     * @param secure send the cookie only over HTTPS (browsers also accept it on http://localhost)
     * @param sameSite {@code Lax} or {@code Strict}
     */
    public record Cookie(@NotBlank String name, boolean secure, @NotBlank String sameSite) {}
}
