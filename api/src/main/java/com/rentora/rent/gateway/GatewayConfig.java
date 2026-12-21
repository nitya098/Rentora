package com.rentora.rent.gateway;

import com.rentora.config.RentoraProperties;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/** Picks the payment gateway from {@code rentora.payments.gateway} and refuses unsafe setups at startup. */
@Configuration(proxyBeanMethods = false)
public class GatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);
    private static final Set<String> DEV_ENVIRONMENTS = Set.of("local", "test", "docker");

    @Bean
    PaymentGateway paymentGateway(PaymentProperties properties, RentoraProperties app, JsonMapper json) {
        return switch (properties.gateway()) {
            case RAZORPAY -> {
                PaymentProperties.Razorpay rzp = properties.razorpay();
                if (rzp.keyId().isBlank() || rzp.keySecret().isBlank() || rzp.webhookSecret().isBlank()) {
                    throw new IllegalStateException("RENTORA_PAYMENTS_GATEWAY=RAZORPAY needs RAZORPAY_KEY_ID, "
                            + "RAZORPAY_KEY_SECRET and RAZORPAY_WEBHOOK_SECRET.");
                }
                if (rzp.keyId().startsWith("rzp_live_") && !properties.allowLiveKeys()) {
                    throw new IllegalStateException("Razorpay live keys are configured but live payments are not "
                            + "enabled (rentora.payments.allow-live-keys). Use test-mode keys (rzp_test_...).");
                }
                log.info("Online payments: Razorpay ({} mode)", rzp.keyId().startsWith("rzp_live_") ? "live" : "test");
                yield new RazorpayGateway(rzp, json);
            }
            case SIMULATED -> {
                if (!DEV_ENVIRONMENTS.contains(app.environment())) {
                    throw new IllegalStateException("The simulated payment gateway is for local development only. "
                            + "Set RENTORA_PAYMENTS_GATEWAY to RAZORPAY or DISABLED for environment '" + app.environment() + "'.");
                }
                log.info("Online payments: simulated gateway (no real money moves)");
                yield new SimulatedGateway(properties.simulated());
            }
            case DISABLED -> {
                log.info("Online payments: disabled");
                yield new DisabledGateway();
            }
        };
    }
}
