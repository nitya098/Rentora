package com.rentora.rent;

import com.rentora.rent.gateway.GatewayMode;
import com.rentora.rent.gateway.PaymentGateway;
import com.rentora.rent.gateway.PaymentGateway.GatewayException;
import com.rentora.rent.gateway.PaymentGateway.GatewayPayment;
import com.rentora.rent.gateway.PaymentProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Catches payments whose webhook never arrived (network trouble, a misconfigured webhook URL). Orders still
 * open after a few minutes are looked up with the gateway; a captured payment is applied, and an order
 * nobody paid within the expiry time is marked failed.
 */
@Service
public class PaymentReconciler {

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciler.class);

    private final PaymentRepository payments;
    private final PaymentService paymentService;
    private final PaymentGateway gateway;
    private final PaymentProperties properties;
    private final Clock clock;

    public PaymentReconciler(PaymentRepository payments, PaymentService paymentService, PaymentGateway gateway,
            PaymentProperties properties, Clock clock) {
        this.payments = payments;
        this.paymentService = paymentService;
        this.gateway = gateway;
        this.properties = properties;
        this.clock = clock;
    }

    public record Result(int checked, int captured, int expired) {}

    public Result reconcile() {
        if (gateway.mode() == GatewayMode.DISABLED) {
            return new Result(0, 0, 0);
        }
        Instant now = clock.instant();
        Instant expiry = now.minus(properties.orderExpiry());
        int checked = 0;
        int captured = 0;
        int expired = 0;
        for (UUID id : payments.findOpenOrdersCreatedBefore(now.minus(properties.reconcileAfter()))) {
            Payment payment = payments.findById(id).orElseThrow();
            checked++;
            try {
                List<GatewayPayment> attempts = gateway.paymentsForOrder(payment.getGatewayOrderId());
                boolean applied = false;
                for (GatewayPayment attempt : attempts) {
                    if ("captured".equals(attempt.status())) {
                        applied = "captured".equals(paymentService.applyGatewayPayment(attempt));
                        break;
                    }
                }
                if (applied) {
                    captured++;
                } else if (paymentService.expire(id, expiry)) {
                    expired++;
                }
            } catch (GatewayException e) {
                log.warn("Couldn't reconcile order {}; will retry", payment.getGatewayOrderId(), e);
            }
        }
        if (checked > 0) {
            log.info("Reconciled {} open orders: {} captured, {} expired", checked, captured, expired);
        }
        return new Result(checked, captured, expired);
    }
}
