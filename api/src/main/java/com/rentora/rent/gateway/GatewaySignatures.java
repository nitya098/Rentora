package com.rentora.rent.gateway;

import com.rentora.common.security.Hashing;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Razorpay's signature scheme (also used by the simulated gateway):
 *
 * <ul>
 *   <li>checkout: hex HMAC-SHA256 of {@code "<order_id>|<payment_id>"} keyed with the API key secret;
 *   <li>webhooks: hex HMAC-SHA256 of the raw request body keyed with the webhook secret.
 * </ul>
 *
 * Comparisons are constant-time.
 */
public final class GatewaySignatures {

    private GatewaySignatures() {}

    public static String checkout(String keySecret, String orderId, String paymentId) {
        return Hashing.hmacSha256Hex(keySecret, orderId + "|" + paymentId);
    }

    public static String webhook(String webhookSecret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 not available", e);
        }
    }

    static boolean matches(String expected, String actual) {
        return actual != null && Hashing.constantTimeEquals(expected, actual.strip().toLowerCase());
    }
}
