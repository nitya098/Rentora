package com.rentora.agreement;

import com.rentora.ai.ChatModel;
import com.rentora.ai.ChatModel.ChatReply;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers a question from the few clauses most likely to cover it. Without an AI model, or if it fails, the
 * relevant clauses are returned so the user can read them.
 */
final class QuestionAnswerer {

    static final int RELEVANT = 4;

    record Answer(String engine, String model, boolean answered, String answer, String evidence, List<Integer> citations,
            boolean verified, List<Integer> relevant) {}

    private QuestionAnswerer() {}

    static Answer withoutAi(List<Clause> relevant) {
        List<Integer> ordinals = relevant.stream().map(Clause::ordinal).toList();
        String answer = relevant.isEmpty()
                ? "No clause seems to mention this. The agreement may not cover it."
                : "These parts of the agreement look relevant. Read them to find your answer.";
        return new Answer(RuleReader.ENGINE, null, false, answer, null, List.of(), false, ordinals);
    }

    static Answer withAi(ChatModel model, JsonMapper json, List<Clause> all, List<Clause> relevant, String question) {
        ChatReply reply = model.complete(Prompts.answerSystem(), Prompts.answerUser(relevant, question));
        JsonNode root = AiReader.object(json, reply.content());
        String answer = AiReader.text(root.path("answer"));
        if (answer == null) {
            throw new ChatModel.AiException("The AI reply had no answer", null);
        }
        List<Integer> allowed = relevant.stream().map(Clause::ordinal).toList();
        List<Integer> citations = AiReader.citations(root, all.size()).stream().filter(allowed::contains).toList();
        String evidence = AiReader.text(root.path("evidence"));
        boolean answered = root.path("answered").asBoolean(true);
        boolean verified = answered && new CitationVerifier(all, null).quoted(evidence, citations);
        return new Answer(AiReader.ENGINE, reply.model(), answered, answer, evidence, citations, verified, allowed);
    }
}
