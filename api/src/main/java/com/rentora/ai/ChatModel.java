package com.rentora.ai;

/** A large language model behind a chat-style API. */
public interface ChatModel {

    boolean enabled();

    /** The model's name, or null when disabled. */
    String model();

    /** Shown to users, e.g. "Google Gemini". */
    String providerName();

    /**
     * Sends one system and one user message and returns the reply.
     *
     * @throws AiException if the provider can't be reached, refuses, or returns nothing usable
     */
    ChatReply complete(String system, String user);

    record ChatReply(String content, String model, int promptTokens, int completionTokens, long latencyMillis) {}

    class AiException extends RuntimeException {
        public AiException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Used when no provider is configured. */
    ChatModel DISABLED = new ChatModel() {
        @Override
        public boolean enabled() {
            return false;
        }

        @Override
        public String model() {
            return null;
        }

        @Override
        public String providerName() {
            return null;
        }

        @Override
        public ChatReply complete(String system, String user) {
            throw new AiException("No AI provider is configured", null);
        }
    };
}
