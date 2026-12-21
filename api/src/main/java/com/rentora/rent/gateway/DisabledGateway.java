package com.rentora.rent.gateway;

import java.util.List;
import java.util.Map;

/** Online payments turned off. Rent tracking and offline payments still work. */
class DisabledGateway implements PaymentGateway {

    @Override
    public GatewayMode mode() {
        return GatewayMode.DISABLED;
    }

    @Override
    public String keyId() {
        return null;
    }

    @Override
    public GatewayOrder createOrder(long amountPaise, String receipt, Map<String, String> notes) {
        throw new IllegalStateException("Online payments are disabled");
    }

    @Override
    public boolean checkoutSignatureValid(String orderId, String paymentId, String signature) {
        return false;
    }

    @Override
    public boolean webhookSignatureValid(byte[] body, String signature) {
        return false;
    }

    @Override
    public List<GatewayPayment> paymentsForOrder(String orderId) {
        return List.of();
    }
}
