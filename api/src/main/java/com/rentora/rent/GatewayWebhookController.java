package com.rentora.rent;

import com.rentora.common.web.PublicEndpoint;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Razorpay calls this; no user token. The HMAC signature over the raw body is the credential, so the body
 * is taken as bytes, exactly as sent.
 */
@RestController
public class GatewayWebhookController {

    private final GatewayWebhookService webhooks;

    public GatewayWebhookController(GatewayWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PublicEndpoint("the Razorpay HMAC signature, checked in code")
    @PostMapping(path = "/api/v1/webhooks/razorpay", consumes = MediaType.ALL_VALUE)
    public Map<String, String> razorpay(@RequestBody byte[] body,
            @RequestHeader(name = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(name = "X-Razorpay-Event-Id", required = false) String eventId) {
        return Map.of("status", webhooks.handle(body, signature, eventId));
    }
}
