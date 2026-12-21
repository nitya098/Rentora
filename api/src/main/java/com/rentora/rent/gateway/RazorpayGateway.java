package com.rentora.rent.gateway;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Razorpay's REST API (orders and payments), authenticated with the key ID and secret (HTTP Basic). */
public class RazorpayGateway implements PaymentGateway {

    private final PaymentProperties.Razorpay settings;
    private final JsonMapper json;
    private final HttpClient http;
    private final String authorization;

    public RazorpayGateway(PaymentProperties.Razorpay settings, JsonMapper json) {
        this.settings = settings;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        this.authorization = "Basic " + Base64.getEncoder()
                .encodeToString((settings.keyId() + ":" + settings.keySecret()).getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public GatewayMode mode() {
        return GatewayMode.RAZORPAY;
    }

    @Override
    public String keyId() {
        return settings.keyId();
    }

    @Override
    public GatewayOrder createOrder(long amountPaise, String receipt, Map<String, String> notes) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountPaise);
        body.put("currency", "INR");
        body.put("receipt", receipt);
        body.put("notes", notes);
        JsonNode order = send(HttpRequest.newBuilder(uri("/v1/orders"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))));
        return new GatewayOrder(order.path("id").asString(), order.path("amount").asLong(), order.path("currency").asString());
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
        JsonNode collection = send(HttpRequest.newBuilder(uri("/v1/orders/" + orderId + "/payments")).GET());
        List<GatewayPayment> payments = new ArrayList<>();
        for (JsonNode p : collection.path("items")) {
            payments.add(toPayment(p));
        }
        return payments;
    }

    /** Reads a Razorpay payment entity (as in API responses and webhook payloads). */
    public static GatewayPayment toPayment(JsonNode p) {
        JsonNode error = p.path("error_description");
        return new GatewayPayment(p.path("id").asString(), p.path("order_id").asString(), p.path("status").asString(),
                p.path("amount").asLong(), p.path("currency").asString(), error.isNull() || error.isMissingNode() ? null : error.asString());
    }

    private URI uri(String path) {
        return URI.create(settings.baseUrl().replaceAll("/+$", "") + path);
    }

    private JsonNode send(HttpRequest.Builder request) {
        HttpResponse<String> response;
        try {
            response = http.send(request.header("Authorization", authorization)
                    .header("Accept", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new GatewayException("Razorpay is unreachable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GatewayException("Interrupted calling Razorpay", e);
        }
        if (response.statusCode() / 100 != 2) {
            // Razorpay errors look like {"error":{"code":"BAD_REQUEST_ERROR","description":"..."}}; never log the key.
            String description = json.readTree(response.body()).path("error").path("description").asString("");
            throw new GatewayException("Razorpay returned " + response.statusCode() + ": " + description, null);
        }
        return json.readTree(response.body());
    }
}
