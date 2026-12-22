package com.rentora.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Calls an OpenAI-style {@code /chat/completions} endpoint. Temperature 0 keeps answers as repeatable as the
 * provider allows. The API key and the prompt are never logged.
 */
public class OpenAiCompatibleChatModel implements ChatModel {

    private final AiProperties settings;
    private final JsonMapper json;
    private final HttpClient http;
    private final URI endpoint;

    public OpenAiCompatibleChatModel(AiProperties settings, JsonMapper json) {
        this.settings = settings;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.endpoint = URI.create(settings.baseUrl().replaceAll("/+$", "") + "/chat/completions");
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public String model() {
        return settings.model();
    }

    @Override
    public String providerName() {
        return settings.providerName();
    }

    @Override
    public ChatReply complete(String system, String user) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", settings.model());
        body.put("messages", List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)));
        body.put("temperature", 0);
        body.put("max_tokens", settings.maxOutputTokens());
        if (settings.jsonMode()) {
            body.put("response_format", Map.of("type", "json_object"));
        }
        if (!settings.reasoningEffort().isBlank()) {
            body.put("reasoning_effort", settings.reasoningEffort());
        }
        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + settings.apiKey())
                .timeout(settings.timeout())
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build();
        long started = System.nanoTime();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new AiException("The AI provider is unreachable: " + e.getClass().getSimpleName(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException("Interrupted calling the AI provider", e);
        }
        long latency = (System.nanoTime() - started) / 1_000_000;
        JsonNode reply;
        try {
            reply = json.readTree(response.body());
        } catch (RuntimeException e) {
            throw new AiException("The AI provider returned " + response.statusCode() + " with a body that isn't JSON", e);
        }
        if (response.statusCode() / 100 != 2) {
            // OpenAI-style errors: {"error":{"message":"..."}}. Some providers wrap them in a list.
            JsonNode error = reply.isArray() ? reply.path(0).path("error") : reply.path("error");
            String message = error.path("message").asString("");
            throw new AiException("The AI provider returned " + response.statusCode()
                    + (message.isBlank() ? "" : ": " + message.substring(0, Math.min(200, message.length()))), null);
        }
        JsonNode choice = reply.path("choices").path(0);
        String content = choice.path("message").path("content").asString("");
        if (content.isBlank()) {
            throw new AiException("The AI provider returned an empty reply (finish reason: "
                    + choice.path("finish_reason").asString("unknown") + ")", null);
        }
        JsonNode usage = reply.path("usage");
        return new ChatReply(content, reply.path("model").asString(settings.model()), usage.path("prompt_tokens").asInt(0),
                usage.path("completion_tokens").asInt(0), latency);
    }
}
