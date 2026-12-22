package com.rentora.agreement;

import com.rentora.ai.AiProperties;
import com.rentora.ai.OpenAiCompatibleChatModel;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;

/**
 * Scores a real AI model on both evaluation sets. Skipped unless {@code RENTORA_EVAL_AI_API_KEY} and
 * {@code RENTORA_EVAL_AI_MODEL} are set (optionally {@code RENTORA_EVAL_AI_BASE_URL}); it makes about 18 API
 * calls. Reports go to {@code target/agreement-eval/}. See docs/agreement-explainer.md.
 */
@EnabledIfEnvironmentVariable(named = "RENTORA_EVAL_AI_API_KEY", matches = ".+")
class LiveAiEvalTest {

    @Test
    void liveModelOnBothSets() throws Exception {
        String base = System.getenv().getOrDefault("RENTORA_EVAL_AI_BASE_URL", "https://generativelanguage.googleapis.com/v1beta/openai");
        AiProperties props = new AiProperties(AiProperties.Provider.OPENAI_COMPATIBLE, "Eval", base,
                System.getenv("RENTORA_EVAL_AI_API_KEY"), System.getenv("RENTORA_EVAL_AI_MODEL"), Duration.ofSeconds(120), true,
                System.getenv().getOrDefault("RENTORA_EVAL_AI_REASONING_EFFORT", ""), 8000, 100, 100);
        JsonMapper json = JsonMapper.builder().build();
        AgreementExplainer explainer = new AgreementExplainer(new OpenAiCompatibleChatModel(props, json), json);
        // AI alone (before merging with the built-in reader) shows what the model itself gets right.
        for (String set : new String[] {"expected", "held-out"}) {
            AgreementEval.Report merged = AgreementEval.run("AI + built-in (" + props.model() + "), " + set, AgreementEval.load(set),
                    clauses -> explainer.explain(clauses).analysis());
            RuleReaderEvalTest.write("ai-" + set + ".md", merged);
            System.out.println(merged.markdown());
        }
    }
}
