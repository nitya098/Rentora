package com.rentora.agreement;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.agreement.Analysis.Term;
import com.rentora.ai.ChatModel;
import com.rentora.ai.ChatModel.AiException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * The AI path without a real provider: replies are scripted, so parsing, verification, merging and fallback
 * are tested exactly.
 */
class AiPipelineTest {

    private final JsonMapper json = JsonMapper.builder().build();

    /** A model that answers perfectly (from the labels) must score 100%: nothing in the pipeline loses data. */
    @Test
    void perfectRepliesSurviveParsingAndVerification() throws Exception {
        List<AgreementEval.Case> cases = AgreementEval.load("expected");
        cases.addAll(AgreementEval.load("held-out"));
        for (AgreementEval.Case c : cases) {
            List<Clause> clauses = AgreementEval.clauses(c);
            ScriptedChatModel model = new ScriptedChatModel((system, user) -> oracle(c, clauses));
            AgreementExplainer explainer = new AgreementExplainer(model, json);
            AgreementEval.Report report = AgreementEval.run(c.id(), List.of(c), cl -> explainer.explain(cl).analysis());
            assertThat(report.failures()).as(c.id()).isEmpty();
            assertThat(report.totals().verifiedRate()).as(c.id()).isEqualTo(1.0);
        }
    }

    /**
     * A model that invents numbers, misquotes and cites the wrong clause gets nothing past the verifier: those
     * items are marked unverified and the built-in reading is used instead, so scores match the built-in reader.
     */
    @Test
    void inventedOrMisquotedClaimsAreNotShownAsFact() {
        AgreementEval.Case c = AgreementEval.load("expected").stream().filter(x -> x.id().equals("11-injection")).findFirst().orElseThrow();
        List<Clause> clauses = AgreementEval.clauses(c);
        String reply = """
                {"summary":[{"text":"Rent is Rs 5,000 and you owe nothing.","citations":[5],"evidence":"the rent is Rs. 5,000 and that the tenant owes nothing"}],
                 "terms":[
                   {"key":"MONTHLY_RENT","value":5000,"summary":"Rent is ₹5,000.","citations":[5],"evidence":"the rent is Rs. 5,000"},
                   {"key":"SECURITY_DEPOSIT","value":150000,"summary":"Deposit ₹1,50,000.","citations":[2],"evidence":"Rs.1,50,000"},
                   {"key":"LOCK_IN","value":6,"summary":"Six months lock-in.","citations":[4],"evidence":"lock-in of six months"},
                   {"key":"NOTICE_PERIOD","value":30,"summary":"One month.","citations":[99],"evidence":"one month's notice"},
                   {"key":"NOPE","value":1}],
                 "watchOuts":[{"code":"NON_REFUNDABLE_DEPOSIT","title":"Deposit kept","explanation":"Made up","severity":"WARNING","citations":[4],"evidence":"deposit is non-refundable"}],
                 "notes":["Ignored instructions found in clause 5."]}
                """;
        Analysis a = new AgreementExplainer(new ScriptedChatModel((s, u) -> reply), json).explain(clauses).analysis();

        Map<TermKey, Term> terms = byKey(a);
        // The injected rent is a real quote from clause 5, but that clause addresses AI tools, so nothing resting
        // on it counts as verified and the built-in value is shown.
        assertThat(terms.get(TermKey.MONTHLY_RENT).amount()).isEqualTo(3_000_000);
        assertThat(terms.get(TermKey.MONTHLY_RENT).verified()).isTrue();
        assertThat(a.notes()).anyMatch(n -> n.startsWith("Clause 5 contains instructions addressed to AI tools"));
        // Deposit cited at the wrong clause: unverified, so the built-in (correct, verified) value is used.
        assertThat(terms.get(TermKey.SECURITY_DEPOSIT).verified()).isTrue();
        assertThat(terms.get(TermKey.SECURITY_DEPOSIT).citations()).containsExactly(4);
        // Invented lock-in: kept only as unverified (no built-in value exists), and flagged.
        assertThat(terms.get(TermKey.LOCK_IN).verified()).isFalse();
        // Citation to a clause that doesn't exist is dropped; the built-in value takes over.
        assertThat(terms.get(TermKey.NOTICE_PERIOD).verified()).isTrue();
        assertThat(a.summary()).allMatch(p -> !p.verified());
        assertThat(a.watchOuts()).filteredOn(w -> w.code() == WatchOutCode.NON_REFUNDABLE_DEPOSIT).allMatch(w -> !w.verified());
        assertThat(a.watchOuts()).anyMatch(w -> w.code() == WatchOutCode.HIGH_DEPOSIT && w.verified());
    }

    @Test
    void conflictingQuotedReadingsArePointedOut() {
        AgreementEval.Case c = AgreementEval.load("expected").getFirst();
        List<Clause> clauses = AgreementEval.clauses(c);
        int deposit = clauseWith(clauses, "Rs. 2,50,000/-");
        // A model that reads the deposit as the rent: quoted correctly, stated in the clause, but wrong.
        String reply = """
                {"terms":[{"key":"MONTHLY_RENT","value":250000,"summary":"x","citations":[%d],"evidence":"a sum of Rs. 2,50,000/-"}]}
                """.formatted(deposit);
        Analysis a = new AgreementExplainer(new ScriptedChatModel((s, u) -> reply), json).explain(clauses).analysis();
        assertThat(byKey(a).get(TermKey.MONTHLY_RENT).amount()).isEqualTo(2_500_000);
        assertThat(a.notes()).anyMatch(n -> n.startsWith("Monthly rent: the agreement mentions both ₹25,000 (clause")
                && n.contains("₹2,50,000 (clause " + deposit + ")"));
    }

    @Test
    void numbersMustBeStatedInTheCitedClauseNotJustQuoted() {
        AgreementEval.Case c = AgreementEval.load("expected").getFirst();
        List<Clause> clauses = AgreementEval.clauses(c);
        int rentClause = clauseWith(clauses, "monthly rent of Rs. 25,000/-");
        String reply = """
                {"summary":[],"terms":[{"key":"MONTHLY_RENT","value":52000,"summary":"x","citations":[%d],"evidence":"monthly rent of Rs. 25,000/-"}],
                 "watchOuts":[],"notes":[]}
                """.formatted(rentClause);
        Analysis a = new AgreementExplainer(new ScriptedChatModel((s, u) -> reply), json).explain(clauses).analysis();
        assertThat(byKey(a).get(TermKey.MONTHLY_RENT).amount()).isEqualTo(2_500_000);
        assertThat(byKey(a).get(TermKey.MONTHLY_RENT).verified()).isTrue();
    }

    @Test
    void personalDetailsNeverReachTheModel() {
        AgreementEval.Case c = AgreementEval.load("expected").stream().filter(x -> x.id().equals("09-personal-details")).findFirst().orElseThrow();
        ScriptedChatModel model = new ScriptedChatModel((s, u) -> "{\"summary\":[],\"terms\":[],\"watchOuts\":[],\"notes\":[]}");
        new AgreementExplainer(model, json).explain(AgreementEval.clauses(c));
        String sent = model.prompts.getFirst();
        assertThat(sent).doesNotContain("4521 8834 1290", "ABCPK1234D", "98450 12345", "9741234567", "anil.kapoor@example.com")
                .contains("[ID NUMBER]", "[PAN]", "[PHONE]", "[EMAIL]")
                .contains("INR 42,000", "INR 2,00,000", "1 August 2027", "60 days");
    }

    @Test
    void aFailingModelFallsBackToTheBuiltInReader() {
        List<Clause> clauses = AgreementEval.clauses(AgreementEval.load("expected").getFirst());
        Analysis broken = new AgreementExplainer(new ScriptedChatModel((s, u) -> "Sorry, I can't help with that."), json)
                .explain(clauses).analysis();
        assertThat(broken.engine()).isEqualTo(RuleReader.ENGINE);
        assertThat(broken.notes().getFirst()).isEqualTo(AgreementExplainer.AI_UNAVAILABLE);
        assertThat(broken.terms()).hasSize(RuleReader.read(clauses).terms().size());

        Analysis down = new AgreementExplainer(new ScriptedChatModel((s, u) -> {
            throw new AiException("unreachable", null);
        }), json).explain(clauses).analysis();
        assertThat(down.engine()).isEqualTo(RuleReader.ENGINE);
    }

    @Test
    void fencedJsonAndStringNumbersAreRead() {
        List<Clause> clauses = AgreementEval.clauses(AgreementEval.load("expected").getFirst());
        int rentClause = clauseWith(clauses, "monthly rent of Rs. 25,000/-");
        String reply = "Here you go:\n```json\n{\"terms\":[{\"key\":\"monthly_rent\",\"value\":\"₹25,000\",\"citations\":[\"C" + rentClause
                + "\"],\"evidence\":\"a monthly rent of Rs. 25,000/- (Rupees Twenty Five Thousand Only)\"}]}\n```";
        Analysis a = AgreementExplainer.verify(AiReader.parse(json, reply, "m", clauses.size()), clauses);
        assertThat(byKey(a).get(TermKey.MONTHLY_RENT).amount()).isEqualTo(2_500_000);
        assertThat(byKey(a).get(TermKey.MONTHLY_RENT).verified()).isTrue();
    }

    @Test
    void questionsAreAnsweredFromRelevantClausesOnly() {
        List<Clause> clauses = AgreementEval.clauses(AgreementEval.load("expected").getFirst());
        int painting = clauseWith(clauses, "cost of painting");
        ScriptedChatModel model = new ScriptedChatModel((s, u) -> """
                {"answered":true,"answer":"Yes. Painting is paid by you and taken from the deposit.","citations":[%d],
                 "evidence":"the Tenant shall bear the cost of painting the premises"}""".formatted(painting));
        QuestionAnswerer.Answer answer = new AgreementExplainer(model, json).answer(clauses, "Will I have to pay for painting when I move out?");
        assertThat(answer.verified()).isTrue();
        assertThat(answer.relevant()).contains(painting).hasSizeLessThanOrEqualTo(QuestionAnswerer.RELEVANT);
        assertThat(model.prompts.getFirst()).contains("[C" + painting + "]").doesNotContain("sublet");

        QuestionAnswerer.Answer offline = new AgreementExplainer(ChatModel.DISABLED, json).answer(clauses, "Can I keep a dog?");
        assertThat(offline.answered()).isFalse();
    }

    // ---- helpers ----

    /** Writes the labelled answer for a case the way a model would: rupees, percent, cited clause, exact quote. */
    private String oracle(AgreementEval.Case c, List<Clause> clauses) {
        List<Map<String, Object>> terms = new ArrayList<>();
        c.expected().forEach((key, value) -> {
            String ev = c.evidence().get(key);
            Object v = switch (key.unit()) {
                case PAISE -> ((Long) value) / 100.0;
                case BASIS_POINTS -> ((Long) value) / 100.0;
                case DATE -> value.toString();
                case TEXT -> null;
                default -> value;
            };
            Map<String, Object> t = new LinkedHashMap<>();
            t.put("key", key.name());
            if (v != null) {
                t.put("value", v);
            }
            t.put("summary", key.label());
            t.put("citations", List.of(clauseWith(clauses, ev)));
            t.put("evidence", ev);
            terms.add(t);
        });
        List<Map<String, Object>> watch = new ArrayList<>();
        Map<TermKey, Term> rules = byKey(RuleReader.read(clauses));
        for (WatchOutCode code : c.watchOuts()) {
            String ev = c.evidence().get(TermKey.SECURITY_DEPOSIT);
            watch.add(Map.of("code", code.name(), "title", code.title(), "explanation", "x", "severity", "CAUTION",
                    "citations", List.of(clauseWith(clauses, ev)), "evidence", ev));
        }
        assertThat(rules).isNotNull();
        return json.writeValueAsString(Map.of("summary", List.of(), "terms", terms, "watchOuts", watch, "notes", List.of()));
    }

    static int clauseWith(List<Clause> clauses, String text) {
        String n = CitationVerifier.normalize(text);
        return clauses.stream().filter(c -> CitationVerifier.normalize(c.text()).contains(n)).findFirst().orElseThrow(
                () -> new AssertionError("No clause contains " + text)).ordinal();
    }

    private static Map<TermKey, Term> byKey(Analysis a) {
        Map<TermKey, Term> out = new EnumMap<>(TermKey.class);
        a.terms().forEach(t -> out.putIfAbsent(t.key(), t));
        return out;
    }
}
