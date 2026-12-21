package com.rentora.rent.gateway;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * @param gateway which payment gateway to use
 * @param allowLiveKeys Razorpay live keys ({@code rzp_live_...}) are refused unless this is true
 * @param orderExpiry an order nobody paid within this time is marked failed
 * @param reconcileAfter orders still open after this long are checked with the gateway, in case a webhook
 *     was missed
 */
@Validated
@ConfigurationProperties(prefix = "rentora.payments")
public record PaymentProperties(
        @NotNull @DefaultValue("SIMULATED") GatewayMode gateway,
        @DefaultValue("false") boolean allowLiveKeys,
        @NotNull @DefaultValue("24h") Duration orderExpiry,
        @NotNull @DefaultValue("10m") Duration reconcileAfter,
        @NotNull @DefaultValue Razorpay razorpay,
        @NotNull @DefaultValue Simulated simulated) {

    public record Razorpay(
            @DefaultValue("") String keyId,
            @DefaultValue("") String keySecret,
            @DefaultValue("") String webhookSecret,
            @DefaultValue("https://api.razorpay.com") String baseUrl) {}

    public record Simulated(
            @DefaultValue("dev-only-simulated-key-secret") String keySecret,
            @DefaultValue("dev-only-simulated-webhook-secret") String webhookSecret) {}
}
