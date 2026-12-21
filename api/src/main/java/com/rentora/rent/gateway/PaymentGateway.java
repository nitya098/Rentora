package com.rentora.rent.gateway;

import java.util.List;
import java.util.Map;

/** What Rentora needs from a payment gateway. Razorpay's model: create an order, the browser pays it. */
public interface PaymentGateway {

    GatewayMode mode();

    /** Public key the browser's checkout needs; null when there is none. */
    String keyId();

    /** Creates an order for exactly {@code amountPaise} INR. {@code receipt} is our reference (max 40 chars). */
    GatewayOrder createOrder(long amountPaise, String receipt, Map<String, String> notes);

    /** The signature the checkout hands the browser after a successful payment. */
    boolean checkoutSignatureValid(String orderId, String paymentId, String signature);

    /** The signature header on a webhook delivery, over the raw request body. */
    boolean webhookSignatureValid(byte[] body, String signature);

    /** Payment attempts on an order, for reconciliation when a webhook may have been missed. */
    List<GatewayPayment> paymentsForOrder(String orderId);

    record GatewayOrder(String id, long amountPaise, String currency) {}

    /** {@code status} uses Razorpay's words: created, authorized, captured, refunded, failed. */
    record GatewayPayment(String id, String orderId, String status, long amountPaise, String currency,
            String errorDescription) {}

    /** The gateway couldn't be reached or refused the request. */
    class GatewayException extends RuntimeException {
        public GatewayException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
