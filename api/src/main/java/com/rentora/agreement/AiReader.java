package com.rentora.agreement;

import com.rentora.agreement.Analysis.Point;
import com.rentora.agreement.Analysis.Severity;
import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import com.rentora.ai.ChatModel;
import com.rentora.ai.ChatModel.AiException;
import com.rentora.ai.ChatModel.ChatReply;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks the AI model to explain the agreement and turns its JSON reply into an {@link Analysis}. Anything
 * malformed is dropped rather than guessed at; nothing is marked verified here (see {@link CitationVerifier}).
 */
final class AiReader {

    static final String ENGINE = "ai";

    static final int MAX_SUMMARY = 8;
    static final int MAX_WATCH_OUTS = 10;
    static final int MAX_NOTES = 4;
    static final int MAX_TEXT = 600;

    record Result(Analysis analysis, ChatReply reply) {}

    private AiReader() {}

    static Result read(ChatModel model, JsonMapper json, List<Clause> clauses) {
        ChatReply reply = model.complete(Prompts.explainSystem(), Prompts.explainUser(clauses));
        return new Result(parse(json, reply.content(), reply.model(), clauses.size()), reply);
    }

    static Analysis parse(JsonMapper json, String content, String model, int clauseCount) {
        JsonNode root = object(json, content);
        List<Point> summary = new ArrayList<>();
        for (JsonNode p : root.path("summary")) {
            String text = text(p.path("text"));
            if (text != null && summary.size() < MAX_SUMMARY) {
                summary.add(new Point(text, text(p.path("evidence")), citations(p, clauseCount), false));
            }
        }
        List<Term> terms = new ArrayList<>();
        for (JsonNode t : root.path("terms")) {
            TermKey key = enumOf(TermKey.class, t.path("key").asString(""));
            if (key == null) {
                continue;
            }
            Long amount = null;
            LocalDate date = null;
            JsonNode value = t.path("value");
            try {
                switch (key.unit()) {
                    case PAISE -> amount = Math.round(number(value) * 100);
                    case BASIS_POINTS -> amount = Math.round(number(value) * 100);
                    case DAYS, MONTHS, DAY_OF_MONTH -> amount = Math.round(number(value));
                    case DATE -> date = LocalDate.parse(value.asString("").strip());
                    case TEXT -> { }
                }
            } catch (RuntimeException e) {
                continue; // A value we can't read is left out rather than guessed.
            }
            if (amount != null && amount < 0) {
                continue;
            }
            String summaryText = text(t.path("summary"));
            terms.add(new Term(key, amount, date, summaryText == null ? key.label() : summaryText, text(t.path("evidence")),
                    citations(t, clauseCount), false));
        }
        List<WatchOut> watchOuts = new ArrayList<>();
        for (JsonNode w : root.path("watchOuts")) {
            WatchOutCode code = enumOf(WatchOutCode.class, w.path("code").asString(""));
            String explanation = text(w.path("explanation"));
            if (explanation == null || watchOuts.size() >= MAX_WATCH_OUTS) {
                continue;
            }
            code = code == null ? WatchOutCode.OTHER : code;
            Severity severity = enumOf(Severity.class, w.path("severity").asString(""));
            String title = text(w.path("title"));
            watchOuts.add(new WatchOut(code, title == null ? code.title() : title, explanation,
                    severity == null ? Severity.CAUTION : severity, text(w.path("evidence")), citations(w, clauseCount), false));
        }
        List<String> notes = new ArrayList<>();
        for (JsonNode n : root.path("notes")) {
            String text = text(n);
            if (text != null && notes.size() < MAX_NOTES) {
                notes.add(text);
            }
        }
        return new Analysis(ENGINE, model, summary, terms, watchOuts, notes);
    }

    /** The reply's JSON object, tolerating markdown fences or text around it. */
    static JsonNode object(JsonMapper json, String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new AiException("The AI reply contained no JSON object", null);
        }
        try {
            JsonNode node = json.readTree(content.substring(start, end + 1));
            if (!node.isObject()) {
                throw new AiException("The AI reply wasn't a JSON object", null);
            }
            return node;
        } catch (AiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new AiException("The AI reply wasn't valid JSON", e);
        }
    }

    static List<Integer> citations(JsonNode item, int clauseCount) {
        List<Integer> out = new ArrayList<>();
        for (JsonNode c : item.path("citations")) {
            int n = c.isNumber() ? c.asInt() : parseCitation(c.asString(""));
            if (n >= 1 && n <= clauseCount && !out.contains(n)) {
                out.add(n);
            }
        }
        return out;
    }

    private static int parseCitation(String s) {
        String digits = s.replaceAll("[^0-9]", "");
        return digits.isEmpty() || digits.length() > 5 ? -1 : Integer.parseInt(digits);
    }

    static String text(JsonNode node) {
        if (node == null || !node.isString()) {
            return null;
        }
        String s = node.asString().strip();
        if (s.isEmpty()) {
            return null;
        }
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) + "…" : s;
    }

    private static double number(JsonNode value) {
        if (value.isNumber()) {
            return value.asDouble();
        }
        String s = value.asString("").replaceAll("[₹,%\\s]|rs\\.?|inr", "");
        return Double.parseDouble(s);
    }

    private static <E extends Enum<E>> E enumOf(Class<E> type, String name) {
        try {
            return Enum.valueOf(type, name.strip().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
