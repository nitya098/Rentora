package com.rentora.ai;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The AI model used to explain agreements. Off by default: Rentora then uses its built-in reader only.
 *
 * @param provider {@code NONE}, or {@code OPENAI_COMPATIBLE} for any service with an OpenAI-style
 *     {@code /chat/completions} endpoint (Google Gemini, OpenAI, Groq, a local Ollama...)
 * @param providerName shown to users before their agreement is sent, e.g. "Google Gemini"
 * @param baseUrl the API base; {@code /chat/completions} is appended
 * @param jsonMode ask the model for a JSON object ({@code response_format}); turn off for providers that
 *     reject it (the reply is still parsed as JSON)
 * @param reasoningEffort sent as {@code reasoning_effort} when set (e.g. "low"); blank leaves the provider default
 * @param analysesPerDay explanations one tenancy may request per day
 * @param questionsPerDay questions one user may ask per day
 */
@Validated
@ConfigurationProperties(prefix = "rentora.ai")
public record AiProperties(
        @NotNull @DefaultValue("NONE") Provider provider,
        @DefaultValue("AI provider") String providerName,
        @DefaultValue("https://generativelanguage.googleapis.com/v1beta/openai") String baseUrl,
        @DefaultValue("") String apiKey,
        @DefaultValue("") String model,
        @NotNull @DefaultValue("90s") Duration timeout,
        @DefaultValue("true") boolean jsonMode,
        @DefaultValue("") String reasoningEffort,
        @Min(500) @Max(32000) @DefaultValue("8000") int maxOutputTokens,
        @Min(1) @DefaultValue("10") int analysesPerDay,
        @Min(1) @DefaultValue("30") int questionsPerDay) {

    public enum Provider {
        NONE,
        OPENAI_COMPATIBLE
    }
}
