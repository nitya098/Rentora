package com.rentora.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rentora.ai.ChatModel.AiException;
import com.rentora.ai.ChatModel.ChatReply;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Talks to a local fake of an OpenAI-style endpoint. */
class OpenAiCompatibleChatModelTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private HttpServer server;
    private final AtomicReference<String> requestBody = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String response = "";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/openai/chat/completions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsAChatCompletionAndReadsTheReply() {
        response = """
                {"model":"gemini-x","choices":[{"message":{"role":"assistant","content":"{\\"ok\\":true}"},"finish_reason":"stop"}],
                 "usage":{"prompt_tokens":120,"completion_tokens":7}}""";
        ChatReply reply = model("low").complete("system text", "user text");
        assertThat(reply.content()).isEqualTo("{\"ok\":true}");
        assertThat(reply.model()).isEqualTo("gemini-x");
        assertThat(reply.promptTokens()).isEqualTo(120);
        assertThat(authorization.get()).isEqualTo("Bearer test-key");
        JsonNode sent = json.readTree(requestBody.get());
        assertThat(sent.path("model").asString()).isEqualTo("test-model");
        assertThat(sent.path("temperature").asInt()).isZero();
        assertThat(sent.path("response_format").path("type").asString()).isEqualTo("json_object");
        assertThat(sent.path("reasoning_effort").asString()).isEqualTo("low");
        assertThat(sent.path("messages").path(0).path("role").asString()).isEqualTo("system");
        assertThat(sent.path("messages").path(1).path("content").asString()).isEqualTo("user text");
    }

    @Test
    void providerErrorsBecomeAiExceptionsWithoutTheKey() {
        status = 429;
        response = "[{\"error\":{\"code\":429,\"message\":\"Resource has been exhausted\"}}]";
        assertThatThrownBy(() -> model("").complete("s", "u")).isInstanceOf(AiException.class)
                .hasMessage("The AI provider returned 429: Resource has been exhausted")
                .message().doesNotContain("test-key");
        assertThat(json.readTree(requestBody.get()).has("reasoning_effort")).isFalse();

        status = 200;
        response = "{\"choices\":[{\"message\":{\"content\":\"\"},\"finish_reason\":\"length\"}]}";
        assertThatThrownBy(() -> model("").complete("s", "u")).hasMessageContaining("empty reply (finish reason: length)");

        response = "<html>gateway</html>";
        assertThatThrownBy(() -> model("").complete("s", "u")).hasMessageContaining("isn't JSON");
    }

    @Test
    void refusesHalfConfiguredOrInsecureSetups() {
        AiConfig config = new AiConfig();
        assertThat(config.chatModel(properties(AiProperties.Provider.NONE, "", "", "https://x"), json).enabled()).isFalse();
        assertThatThrownBy(() -> config.chatModel(properties(AiProperties.Provider.OPENAI_COMPATIBLE, "", "m", "https://x"), json))
                .hasMessageContaining("RENTORA_AI_API_KEY");
        assertThatThrownBy(() -> config.chatModel(properties(AiProperties.Provider.OPENAI_COMPATIBLE, "k", "m", "http://example.com"), json))
                .hasMessageContaining("https");
        assertThat(config.chatModel(properties(AiProperties.Provider.OPENAI_COMPATIBLE, "k", "m", "http://localhost:11434/v1"), json)
                .enabled()).isTrue();
    }

    private ChatModel model(String effort) {
        return new OpenAiCompatibleChatModel(new AiProperties(AiProperties.Provider.OPENAI_COMPATIBLE, "Test",
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta/openai/", "test-key", "test-model",
                Duration.ofSeconds(5), true, effort, 4000, 10, 30), json);
    }

    private static AiProperties properties(AiProperties.Provider provider, String key, String model, String url) {
        return new AiProperties(provider, "Test", url, key, model, Duration.ofSeconds(5), true, "", 4000, 10, 30);
    }
}
