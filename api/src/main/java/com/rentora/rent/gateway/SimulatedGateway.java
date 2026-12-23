package com.rentora.rent.gateway;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A stand-in for Razorpay that needs no account or network, for local development, CI and demos. It
 * creates orders, and {@link #pay} produces what Razorpay would: a payment ID, a checkout signature and a
 * signed webhook body, so the real verification and webhook code paths run unchanged.
 */
public class SimulatedGateway implements PaymentGateway {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PaymentProperties.Simulated settings;
    private final Map<String, GatewayOrder> orders = new ConcurrentHashMap<>();
    private final Map<String, List<GatewayPayment>> payments = new ConcurrentHashMap<>();

    public SimulatedGateway(PaymentProperties.Simulated settings) {
        this.settings = settings;
    }

    @Override
    public GatewayMode mode() {
        return GatewayMode.SIMULATED;
    }

    @Override
    public String keyId() {
        return "rzp_test_simulated";
    }

    @Override
    public GatewayOrder createOrder(long amountPaise, String receipt, Map<String, String> notes) {
        GatewayOrder order = new GatewayOrder("order_sim" + randomId(), amountPaise, "INR");
        orders.put(order.id(), order);
        return order;
    }

    @Override
    public boolean checkoutSignatureValid(String orderId, String paymentId, String signature) {
        return GatewaySignatures.matches(GatewaySignatures.checkout(settings.keySecret(), orderId, paymentId), signature);
    }

    @Override
    public boolean webhookSignatureValid(byte[] body, String signature) {
        return GatewaySignatures.matches(GatewaySignatures.webhook(settings.webhookSecret(), body), signature);
    }

    @Override
    public List<GatewayPayment> paymentsForOrder(String orderId) {
        return List.copyOf(payments.getOrDefault(orderId, List.of()));
    }

    /** What the browser and Razorpay's servers would each receive after a simulated payment attempt. */
    public record Attempt(GatewayPayment payment, String checkoutSignature, byte[] webhookBody, String webhookSignature,
            String eventId) {}

    /**
     * Simulates the tenant completing (or failing) checkout for an order. Returns null for an unknown order.
     */
    public Attempt pay(String orderId, boolean succeed) {
        GatewayOrder order = orders.get(orderId);
        if (order == null) {
            return null;
        }
        GatewayPayment payment = new GatewayPayment("pay_sim" + randomId(), orderId, succeed ? "captured" : "failed",
                order.amountPaise(), "INR", succeed ? null : "Payment declined by the simulated bank");
        payments.computeIfAbsent(orderId, k -> new ArrayList<>()).add(payment);
        String event = succeed ? "payment.captured" : "payment.failed";
        String body = """
                {"entity":"event","account_id":"acc_simulated","event":"%s","contains":["payment"],\
                "payload":{"payment":{"entity":{"id":"%s","entity":"payment","amount":%d,"currency":"INR",\
                "status":"%s","order_id":"%s","method":"upi","error_description":%s}}},"created_at":%d}"""
                .formatted(event, payment.id(), payment.amountPaise(), payment.status(), orderId,
                        succeed ? "null" : "\"" + payment.errorDescription() + "\"", System.currentTimeMillis() / 1000);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return new Attempt(payment,
                succeed ? GatewaySignatures.checkout(settings.keySecret(), orderId, payment.id()) : null,
                bytes, GatewaySignatures.webhook(settings.webhookSecret(), bytes), "evt_sim" + randomId());
    }

    private static String randomId() {
        byte[] bytes = new byte[7];
        RANDOM.nextBytes(bytes);
        return "_" + HexFormat.of().formatHex(bytes);
    }
}
