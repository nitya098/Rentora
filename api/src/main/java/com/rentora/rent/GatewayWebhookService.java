package com.rentora.rent;

import com.rentora.common.security.Hashing;
import com.rentora.common.web.ApiException;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.rent.gateway.RazorpayGateway;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Handles webhook deliveries from the payment gateway.
 *
 * <p>The signature over the raw body is checked before anything is parsed. Each event ID is remembered,
 * so a redelivery is acknowledged without being applied again; applying a payment is idempotent anyway.
 */
@Service
public class GatewayWebhookService {

    private static final Logger log = LoggerFactory.getLogger(GatewayWebhookService.class);

    private final PaymentGateway gateway;
    private final PaymentService paymentService;
    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final com.rentora.monitoring.RentoraMetrics metrics;
    private final Clock clock;

    public GatewayWebhookService(PaymentGateway gateway, PaymentService paymentService, JdbcClient jdbc, JsonMapper json,
            Clock clock, com.rentora.monitoring.RentoraMetrics metrics) {
        this.metrics = metrics;
        this.gateway = gateway;
        this.paymentService = paymentService;
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /** Returns what happened, for the response body and logs. */
    @Transactional
    public String handle(byte[] body, String signature, String eventIdHeader) {
        if (!gateway.webhookSignatureValid(body, signature)) {
            log.warn("Rejected a payment webhook with a missing or invalid signature");
            metrics.webhook("invalid_signature");
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature", "Webhook signature did not match.");
        }
        String eventId = eventIdHeader != null && !eventIdHeader.isBlank()
                ? eventIdHeader.strip()
                : "sha256:" + Hashing.sha256Hex(new String(body, StandardCharsets.UTF_8));
        boolean seen = jdbc.sql("select exists (select 1 from gateway_events where event_id = :id)")
                .param("id", eventId)
                .query(Boolean.class)
                .single();
        if (seen) {
            metrics.webhook("duplicate");
            return "duplicate";
        }
        JsonNode event;
        try {
            event = json.readTree(body);
        } catch (JacksonException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed event", "Webhook body is not JSON.");
        }
        String type = event.path("event").asString("");
        JsonNode payment = event.path("payload").path("payment").path("entity");
        String outcome = switch (type) {
            case "payment.captured", "payment.failed", "order.paid" -> payment.isObject()
                    ? paymentService.applyGatewayPayment(RazorpayGateway.toPayment(payment))
                    : "ignored: no payment in payload";
            default -> "ignored: event type";
        };
        jdbc.sql("""
                        insert into gateway_events (event_id, event_type, received_at, outcome)
                        values (:id, :type, :now, :outcome) on conflict do nothing
                        """)
                .param("id", eventId)
                .param("type", type.isEmpty() ? "unknown" : type.length() > 60 ? type.substring(0, 60) : type)
                .param("now", Timestamp.from(clock.instant()))
                .param("outcome", outcome)
                .update();
        log.info("Payment webhook {} ({}): {}", eventId, type, outcome);
        metrics.webhook(outcome.startsWith("ignored") ? "ignored" : "applied");
        return outcome;
    }
}
