package com.rentora.rent.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** Expected values computed independently with {@code openssl dgst -sha256 -hmac}. */
class GatewaySignaturesTest {

    @Test
    void checkoutSignatureIsHmacOfOrderAndPaymentIds() {
        assertThat(GatewaySignatures.checkout("test_secret_123", "order_DBJOWzybf0sJbb", "pay_DBJOk4QeQ0X9fb"))
                .isEqualTo("a05a20d083eb1669e9a705b3b30206b00fc4c00c365f6c1c4ac92a2b97738d48");
    }

    @Test
    void webhookSignatureIsHmacOfTheRawBody() {
        byte[] body = "{\"event\":\"payment.captured\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(GatewaySignatures.webhook("whsec_abc", body))
                .isEqualTo("d5184f12f35b3c03fdf78605e884ce20427acd4e9dd264a024c79c0921af4d07");
    }

    @Test
    void verificationRejectsTamperedOrMissingSignatures() {
        RazorpayGateway gateway = new RazorpayGateway(
                new PaymentProperties.Razorpay("rzp_test_x", "test_secret_123", "whsec_abc", "http://unused"), null);
        assertThat(gateway.checkoutSignatureValid("order_DBJOWzybf0sJbb", "pay_DBJOk4QeQ0X9fb",
                "A05A20D083EB1669E9A705B3B30206B00FC4C00C365F6C1C4AC92A2B97738D48")).isTrue();
        assertThat(gateway.checkoutSignatureValid("order_DBJOWzybf0sJbb", "pay_OTHER",
                "a05a20d083eb1669e9a705b3b30206b00fc4c00c365f6c1c4ac92a2b97738d48")).isFalse();
        assertThat(gateway.webhookSignatureValid("{\"event\":\"payment.captured\"} ".getBytes(StandardCharsets.UTF_8),
                "d5184f12f35b3c03fdf78605e884ce20427acd4e9dd264a024c79c0921af4d07")).isFalse();
        assertThat(gateway.webhookSignatureValid(new byte[0], null)).isFalse();
    }
}
