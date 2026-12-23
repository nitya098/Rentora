package com.rentora.agreement;

import com.rentora.agreement.Analysis.Term;
import com.rentora.ai.ChatModel;
import com.rentora.ai.ChatModel.AiException;
import com.rentora.monitoring.RentoraMetrics;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Explains an agreement: the built-in reader always runs; when an AI model is configured its reading is
 * verified against the text and merged in. If the AI fails, the built-in reading is returned with a note.
 */
@Component
public class AgreementExplainer {

    private static final Logger log = LoggerFactory.getLogger(AgreementExplainer.class);

    static final String AI_UNAVAILABLE = "The AI reader couldn't be reached, so this is Rentora's built-in reading. Try again later for a fuller explanation.";

    private final ChatModel model;
    private final JsonMapper json;

    private final RentoraMetrics metrics;

    @Autowired
    public AgreementExplainer(ChatModel model, JsonMapper json, RentoraMetrics metrics) {
        this.model = model;
        this.json = json;
        this.metrics = metrics;
    }

    /** For tests and tools that run without Spring. */
    public AgreementExplainer(ChatModel model, JsonMapper json) {
        this(model, json, null);
    }

    private void record(String kind, String engine, String outcome, long startNanos) {
        if (metrics != null) {
            metrics.ai(kind, engine, outcome, Duration.ofNanos(System.nanoTime() - startNanos));
        }
    }

    public record Explanation(Analysis analysis, String promptVersion, long latencyMillis, int promptTokens, int completionTokens) {}

    public boolean aiEnabled() {
        return model.enabled();
    }

    public String providerName() {
        return model.providerName();
    }

    public Explanation explain(List<Clause> clauses) {
        return explain(clauses, true);
    }

    /** @param allowAi false keeps the text away from the AI provider (the demo sandbox): built-in reader only */
    public Explanation explain(List<Clause> clauses, boolean allowAi) {
        long started = System.nanoTime();
        Analysis rules = verify(RuleReader.read(clauses), clauses);
        if (!model.enabled() || !allowAi) {
            record("explain", "rules", "ok", started);
            return new Explanation(rules, null, 0, 0, 0);
        }
        try {
            AiReader.Result result = AiReader.read(model, json, clauses);
            Analysis ai = distrust(verify(result.analysis(), clauses), RuleReader.instructionClauses(clauses));
            Analysis merged = Merger.merge(ai, rules);
            log.info("Agreement explained by {}: {} terms ({} verified), {} watch-outs, {} ms", result.reply().model(),
                    merged.terms().size(), merged.terms().stream().filter(Term::verified).count(), merged.watchOuts().size(),
                    result.reply().latencyMillis());
            record("explain", "ai", "ok", started);
            if (metrics != null) {
                metrics.aiTokens(result.reply().promptTokens(), result.reply().completionTokens());
            }
            return new Explanation(merged, Prompts.VERSION, result.reply().latencyMillis(), result.reply().promptTokens(),
                    result.reply().completionTokens());
        } catch (AiException e) {
            log.warn("AI explanation failed, using the built-in reader: {}", e.getMessage());
            record("explain", "ai", "fallback", started);
            List<String> notes = new ArrayList<>(rules.notes());
            notes.addFirst(AI_UNAVAILABLE);
            return new Explanation(new Analysis(rules.engine(), null, rules.summary(), rules.terms(), rules.watchOuts(), notes),
                    null, 0, 0, 0);
        }
    }

    public QuestionAnswerer.Answer answer(List<Clause> clauses, String question) {
        return answer(clauses, question, true);
    }

    /** @param allowAi false keeps the text away from the AI provider (the demo sandbox): relevant clauses only */
    public QuestionAnswerer.Answer answer(List<Clause> clauses, String question, boolean allowAi) {
        long started = System.nanoTime();
        List<Clause> relevant = ClauseSearch.top(clauses, question, QuestionAnswerer.RELEVANT);
        if (!model.enabled() || !allowAi || relevant.isEmpty()) {
            record("question", "rules", "ok", started);
            return QuestionAnswerer.withoutAi(relevant);
        }
        try {
            QuestionAnswerer.Answer answer = QuestionAnswerer.withAi(model, json, clauses, relevant, question);
            record("question", "ai", "ok", started);
            return answer;
        } catch (AiException e) {
            log.warn("AI answer failed, returning relevant clauses: {}", e.getMessage());
            record("question", "ai", "fallback", started);
            return QuestionAnswerer.withoutAi(relevant);
        }
    }

    /**
     * A quote proves the words are in the agreement, not that the model read them correctly. Items resting on a
     * clause that addresses AI tools (a prompt-injection attempt) are therefore never shown as verified.
     */
    static Analysis distrust(Analysis a, Set<Integer> suspicious) {
        if (suspicious.isEmpty()) {
            return a;
        }
        Predicate<List<Integer>> tainted = c -> c.stream().anyMatch(suspicious::contains);
        return new Analysis(a.engine(), a.model(),
                a.summary().stream().map(p -> tainted.test(p.citations()) ? new Analysis.Point(p.text(), p.evidence(), p.citations(), false) : p).toList(),
                a.terms().stream().map(t -> tainted.test(t.citations()) ? t.withVerified(false) : t).toList(),
                a.watchOuts().stream().map(w -> tainted.test(w.citations()) ? w.withVerified(false) : w).toList(),
                a.notes());
    }

    /** Verifies against the text; deposits written as "N months' rent" are checked against the rent found. */
    static Analysis verify(Analysis analysis, List<Clause> clauses) {
        Long rent = analysis.terms().stream().filter(t -> t.key() == TermKey.MONTHLY_RENT).map(Term::amount).findFirst().orElse(null);
        return new CitationVerifier(clauses, rent).verify(analysis);
    }
}
