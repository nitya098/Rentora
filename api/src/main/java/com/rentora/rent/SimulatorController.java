package com.rentora.rent;

import com.rentora.common.web.ApiException;
import com.rentora.common.web.CurrentUser;
import com.rentora.rent.RentViews.SimulateRequest;
import com.rentora.rent.RentViews.SimulatedCheckout;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.rent.gateway.SimulatedGateway;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for Razorpay Checkout when the simulated gateway is on (local development and demos only; the
 * app refuses to start with it anywhere else). It also delivers the signed webhook Razorpay would send, so
 * the real verification path runs.
 */
@RestController
public class SimulatorController {

    private static final Logger log = LoggerFactory.getLogger(SimulatorController.class);
    static final long WEBHOOK_DELAY_MILLIS = 1500;

    private final PaymentGateway gateway;
    private final PaymentRepository payments;
    private final GatewayWebhookService webhooks;

    public SimulatorController(PaymentGateway gateway, PaymentRepository payments, GatewayWebhookService webhooks) {
        this.gateway = gateway;
        this.payments = payments;
        this.webhooks = webhooks;
    }

    @PostMapping("/api/v1/payments/simulator/{orderId}")
    public SimulatedCheckout pay(@AuthenticationPrincipal Jwt jwt, @PathVariable String orderId,
            @RequestBody SimulateRequest request) {
        if (!(gateway instanceof SimulatedGateway simulated)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Not found", "The payment simulator is not enabled.");
        }
        UUID userId = CurrentUser.id(jwt);
        payments.findByGatewayOrderId(orderId)
                .filter(p -> p.getPayerId().equals(userId))
                .orElseThrow(PaymentService::notFound);
        SimulatedGateway.Attempt attempt = simulated.pay(orderId, request.succeed());
        if (attempt == null) {
            throw PaymentService.notFound();
        }
        if (!request.succeed()) {
            // Razorpay tells the browser and, separately, sends the webhook; here both happen at once.
            webhooks.handle(attempt.webhookBody(), attempt.webhookSignature(), attempt.eventId());
            return new SimulatedCheckout(false, orderId, attempt.payment().id(), null, attempt.payment().errorDescription());
        }
        // Razorpay's webhook arrives separately, usually a moment after the browser's callback. Deliver it the
        // same way, so both paths (and their race) are exercised; whichever comes second changes nothing.
        Thread.ofVirtual().name("simulated-webhook").start(() -> {
            try {
                Thread.sleep(WEBHOOK_DELAY_MILLIS);
                webhooks.handle(attempt.webhookBody(), attempt.webhookSignature(), attempt.eventId());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                log.warn("Simulated webhook delivery failed", e);
            }
        });
        return new SimulatedCheckout(true, orderId, attempt.payment().id(), attempt.checkoutSignature(), null);
    }
}
