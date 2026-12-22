package com.rentora.agreement;

import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Scores an agreement reader against the hand-labelled set in {@code src/test/resources/agreement-eval}.
 *
 * <ul>
 *   <li><b>Term accuracy</b>: expected terms found with the right value.
 *   <li><b>Invented terms</b>: terms reported that the agreement doesn't state (hallucinations).
 *   <li><b>Wrong values</b>: terms found with a different value.
 *   <li><b>Citation accuracy</b>: correct terms whose citation points at the clause holding the evidence.
 *   <li><b>Verified rate</b>: reported terms that passed {@link CitationVerifier}.
 *   <li><b>Watch-outs</b>: precision and recall on the codes.
 * </ul>
 */
public final class AgreementEval {

    public record Case(String id, String text, Map<TermKey, Object> expected, Map<TermKey, String> evidence, Set<WatchOutCode> watchOuts) {}

    public record Totals(int expected, int correct, int wrong, int missed, int invented, int citationsOk, int reported, int verified,
            int watchTp, int watchFp, int watchFn) {
        public double termAccuracy() {
            return ratio(correct, expected);
        }

        public double citationAccuracy() {
            return ratio(citationsOk, correct);
        }

        public double verifiedRate() {
            return ratio(verified, reported);
        }

        public double watchPrecision() {
            return ratio(watchTp, watchTp + watchFp);
        }

        public double watchRecall() {
            return ratio(watchTp, watchTp + watchFn);
        }
    }

    public record Report(Totals totals, String markdown, List<String> failures) {}

    private AgreementEval() {}

    public static List<Case> load(String set) {
        JsonMapper json = JsonMapper.builder().build();
        JsonNode root = json.readTree(resource("agreement-eval/" + set + ".json"));
        List<Case> cases = new ArrayList<>();
        for (JsonNode c : root.path("cases")) {
            String id = c.path("id").asString();
            Map<TermKey, Object> expected = new EnumMap<>(TermKey.class);
            Map<TermKey, String> evidence = new EnumMap<>(TermKey.class);
            for (var e : c.path("terms").properties()) {
                TermKey key = TermKey.valueOf(e.getKey());
                JsonNode v = e.getValue().path("value");
                expected.put(key, switch (key.unit()) {
                    case DATE -> LocalDate.parse(v.asString());
                    case TEXT -> Boolean.TRUE;
                    default -> v.asLong();
                });
                evidence.put(key, e.getValue().path("evidence").asString());
            }
            Set<WatchOutCode> watch = new HashSet<>();
            c.path("watchOuts").forEach(w -> watch.add(WatchOutCode.valueOf(w.asString())));
            cases.add(new Case(id, resource("agreement-eval/cases/" + id + ".txt"), expected, evidence, watch));
        }
        return cases;
    }

    public static List<Clause> clauses(Case c) {
        return ClauseSplitter.split(List.of(c.text()));
    }

    public static Report run(String title, List<Case> cases, Function<List<Clause>, Analysis> reader) {
        int expected = 0, correct = 0, wrong = 0, missed = 0, invented = 0, citationsOk = 0, reported = 0, verified = 0;
        int tp = 0, fp = 0, fn = 0;
        List<String> failures = new ArrayList<>();
        Map<TermKey, int[]> perTerm = new LinkedHashMap<>();
        StringBuilder rows = new StringBuilder();
        for (Case c : cases) {
            List<Clause> clauses = clauses(c);
            Analysis a = reader.apply(clauses);
            Map<TermKey, Term> got = new EnumMap<>(TermKey.class);
            a.terms().forEach(t -> got.putIfAbsent(t.key(), t));
            int caseCorrect = 0;
            for (TermKey key : TermKey.values()) {
                Object want = c.expected().get(key);
                Term t = got.get(key);
                int[] counts = perTerm.computeIfAbsent(key, k -> new int[3]);
                if (t != null) {
                    reported++;
                    if (t.verified()) {
                        verified++;
                    }
                }
                if (want == null) {
                    if (t != null) {
                        invented++;
                        failures.add(c.id() + ": invented " + key + " = " + value(t));
                    }
                    continue;
                }
                expected++;
                counts[0]++;
                if (t == null) {
                    missed++;
                    failures.add(c.id() + ": missed " + key);
                    continue;
                }
                if (!matches(want, t)) {
                    wrong++;
                    failures.add(c.id() + ": " + key + " expected " + want + " got " + value(t));
                    continue;
                }
                correct++;
                caseCorrect++;
                counts[1]++;
                String ev = CitationVerifier.normalize(c.evidence().get(key));
                boolean cited = t.citations().stream().anyMatch(n -> clauses.stream()
                        .anyMatch(cl -> cl.ordinal() == n && CitationVerifier.normalize(cl.text()).contains(ev)));
                if (cited) {
                    citationsOk++;
                    counts[2]++;
                } else {
                    failures.add(c.id() + ": " + key + " cites " + t.citations() + ", not the clause with \"" + c.evidence().get(key) + "\"");
                }
            }
            Set<WatchOutCode> codes = new TreeSet<>();
            a.watchOuts().stream().map(WatchOut::code).forEach(codes::add);
            int caseTp = 0;
            for (WatchOutCode code : codes) {
                if (c.watchOuts().contains(code)) {
                    tp++;
                    caseTp++;
                } else {
                    fp++;
                    failures.add(c.id() + ": unexpected watch-out " + code);
                }
            }
            for (WatchOutCode code : c.watchOuts()) {
                if (!codes.contains(code)) {
                    fn++;
                    failures.add(c.id() + ": missed watch-out " + code);
                }
            }
            rows.append("| ").append(c.id()).append(" | ").append(caseCorrect).append("/").append(c.expected().size())
                    .append(" | ").append(caseTp).append("/").append(c.watchOuts().size()).append(" |\n");
        }
        Totals totals = new Totals(expected, correct, wrong, missed, invented, citationsOk, reported, verified, tp, fp, fn);
        StringBuilder md = new StringBuilder();
        md.append("## ").append(title).append("\n\n")
                .append("| Measure | Result |\n|---|---|\n")
                .append("| Term accuracy | ").append(pct(totals.termAccuracy())).append(" (").append(correct).append("/").append(expected).append(") |\n")
                .append("| Wrong values | ").append(wrong).append(" |\n")
                .append("| Missed terms | ").append(missed).append(" |\n")
                .append("| Invented terms | ").append(invented).append(" |\n")
                .append("| Citation accuracy | ").append(pct(totals.citationAccuracy())).append(" |\n")
                .append("| Verified against the text | ").append(pct(totals.verifiedRate())).append(" (").append(verified).append("/").append(reported).append(") |\n")
                .append("| Watch-out precision | ").append(pct(totals.watchPrecision())).append(" |\n")
                .append("| Watch-out recall | ").append(pct(totals.watchRecall())).append(" |\n\n")
                .append("| Term | Found correctly | Cited correctly |\n|---|---|---|\n");
        perTerm.forEach((k, v) -> {
            if (v[0] > 0) {
                md.append("| ").append(k.label()).append(" | ").append(v[1]).append("/").append(v[0]).append(" | ").append(v[2]).append("/").append(v[1]).append(" |\n");
            }
        });
        md.append("\n| Case | Terms | Watch-outs |\n|---|---|---|\n").append(rows);
        if (!failures.isEmpty()) {
            md.append("\nDifferences:\n\n");
            failures.forEach(f -> md.append("- ").append(f).append('\n'));
        }
        return new Report(totals, md.toString(), failures);
    }

    private static boolean matches(Object want, Term t) {
        return switch (t.key().unit()) {
            case DATE -> want.equals(t.date());
            case TEXT -> true;
            default -> t.amount() != null && ((Long) want).longValue() == t.amount();
        };
    }

    private static String value(Term t) {
        return t.date() != null ? t.date().toString() : t.amount() != null ? t.amount().toString() : "(text)";
    }

    private static double ratio(int a, int b) {
        return b == 0 ? 1.0 : (double) a / b;
    }

    static String pct(double v) {
        return String.format(Locale.ROOT, "%.1f%%", v * 100);
    }

    private static String resource(String path) {
        try (InputStream in = AgreementEval.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("Missing test resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
