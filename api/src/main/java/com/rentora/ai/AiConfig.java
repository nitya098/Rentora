package com.rentora.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/** Picks the AI model from {@code rentora.ai.provider} and refuses half-configured setups at startup. */
@Configuration(proxyBeanMethods = false)
public class AiConfig {

    private static final Logger log = LoggerFactory.getLogger(AiConfig.class);

    @Bean
    ChatModel chatModel(AiProperties properties, JsonMapper json) {
        return switch (properties.provider()) {
            case NONE -> {
                log.info("Agreement explainer: built-in reader only (no AI provider configured)");
                yield ChatModel.DISABLED;
            }
            case OPENAI_COMPATIBLE -> {
                if (properties.apiKey().isBlank() || properties.model().isBlank()) {
                    throw new IllegalStateException("RENTORA_AI_PROVIDER=OPENAI_COMPATIBLE needs RENTORA_AI_API_KEY and RENTORA_AI_MODEL.");
                }
                if (!properties.baseUrl().startsWith("https://") && !properties.baseUrl().matches("http://(localhost|127\\.0\\.0\\.1)(:\\d+)?(/.*)?")) {
                    throw new IllegalStateException("RENTORA_AI_BASE_URL must use https (plain http is only allowed for localhost).");
                }
                log.info("Agreement explainer: {} model {}", properties.providerName(), properties.model());
                yield new OpenAiCompatibleChatModel(properties, json);
            }
        };
    }
}
