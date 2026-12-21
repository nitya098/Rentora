package com.rentora.rent.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rentora.rent.gateway.PaymentGateway.GatewayException;
import com.rentora.rent.gateway.PaymentGateway.GatewayOrder;
import com.rentora.rent.gateway.PaymentGateway.GatewayPayment;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real HTTP client against a local stand-in for api.razorpay.com. */
class RazorpayGatewayTest {

    private HttpServer server;
    private RazorpayGateway gateway;
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/orders", exchange -> {
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String path = exchange.getRequestURI().getPath();
            String response;
            int status = 200;
            if (path.equals("/v1/orders")) {
                response = lastBody.get().contains("\"amount\":13,")
                        ? "{\"error\":{\"code\":\"BAD_REQUEST_ERROR\",\"description\":\"Amount too low\"}}"
                        : "{\"id\":\"order_Ab12\",\"entity\":\"order\",\"amount\":1800000,\"currency\":\"INR\",\"status\":\"created\"}";
                status = response.contains("error") ? 400 : 200;
            } else {
                response = """
                        {"entity":"collection","count":2,"items":[
                         {"id":"pay_F1","order_id":"order_Ab12","status":"failed","amount":1800000,"currency":"INR","error_description":"Bank declined"},
                         {"id":"pay_C2","order_id":"order_Ab12","status":"captured","amount":1800000,"currency":"INR","error_description":null}]}
                        """;
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        gateway = new RazorpayGateway(new PaymentProperties.Razorpay("rzp_test_key", "secret", "whsec",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/"), JsonMapper.builder().build());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void createsOrdersWithBasicAuthAndTheExactAmount() {
        GatewayOrder order = gateway.createOrder(1_800_000, "rentora-abc", Map.of("tenancy_id", "t1"));

        assertThat(order).isEqualTo(new GatewayOrder("order_Ab12", 1_800_000, "INR"));
        assertThat(lastAuth.get()).isEqualTo("Basic cnpwX3Rlc3Rfa2V5OnNlY3JldA=="); // rzp_test_key:secret
        assertThat(lastBody.get()).contains("\"amount\":1800000", "\"currency\":\"INR\"", "\"receipt\":\"rentora-abc\"",
                "\"tenancy_id\":\"t1\"");
    }

    @Test
    void readsPaymentAttemptsForAnOrder() {
        List<GatewayPayment> payments = gateway.paymentsForOrder("order_Ab12");

        assertThat(payments).containsExactly(
                new GatewayPayment("pay_F1", "order_Ab12", "failed", 1_800_000, "INR", "Bank declined"),
                new GatewayPayment("pay_C2", "order_Ab12", "captured", 1_800_000, "INR", null));
    }

    @Test
    void reportsErrorsWithoutLeakingTheKey() {
        assertThatThrownBy(() -> gateway.createOrder(13, "x", Map.of()))
                .isInstanceOf(GatewayException.class)
                .hasMessageContaining("400")
                .hasMessageContaining("Amount too low")
                .hasMessageNotContaining("secret");
    }

    @Test
    void unreachableGatewayIsAGatewayException() {
        server.stop(0);
        assertThatThrownBy(() -> gateway.paymentsForOrder("order_x")).isInstanceOf(GatewayException.class);
    }
}
