package com.rentora.agreement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Finds the clauses most likely to answer a question: BM25 ranking over word stems, with the synonyms rental
 * agreements use ("advance" for deposit, "vacate" for leaving, "licensee" for tenant).
 */
final class ClauseSearch {

    private static final Set<String> STOP = Set.of("a", "an", "the", "is", "are", "am", "i", "my", "me", "we", "our", "you", "your",
            "can", "do", "does", "did", "to", "of", "in", "on", "for", "and", "or", "if", "it", "be", "will", "would", "should",
            "what", "when", "how", "who", "which", "there", "this", "that", "with", "at", "by", "as", "any", "have", "has", "shall",
            "may", "about", "from", "get", "allowed", "much", "many", "say", "says", "agreement");

    private static final Map<String, List<String>> RAW_SYNONYMS = Map.ofEntries(
            Map.entry("deposit", List.of("advanc", "secur")),
            Map.entry("advanc", List.of("deposit")),
            Map.entry("leav", List.of("vacat", "termin", "notic")),
            Map.entry("vacat", List.of("leav", "termin", "notic")),
            Map.entry("move", List.of("vacat", "leav")),
            Map.entry("quit", List.of("vacat", "termin")),
            Map.entry("end", List.of("termin", "notic")),
            Map.entry("termin", List.of("notic", "vacat")),
            Map.entry("refund", List.of("return", "repay")),
            Map.entry("back", List.of("refund", "return")),
            Map.entry("rent", List.of("licens", "fee")),
            Map.entry("late", List.of("delay", "due", "interest")),
            Map.entry("increas", List.of("escal", "enhanc", "hike")),
            Map.entry("hike", List.of("increas", "escal", "enhanc")),
            Map.entry("pet", List.of("anim", "dog", "cat")),
            Map.entry("dog", List.of("pet", "anim")),
            Map.entry("guest", List.of("visitor", "occup")),
            Map.entry("bill", List.of("electr", "water", "charg")),
            Map.entry("electr", List.of("bill", "meter")),
            Map.entry("repair", List.of("mainten", "damag")),
            Map.entry("paint", List.of("whitewash", "colour")),
            Map.entry("sublet", List.of("sub", "assign")),
            Map.entry("enter", List.of("inspect", "visit", "access")),
            Map.entry("inspect", List.of("enter", "visit")));

    private static final Map<String, List<String>> SYNONYMS = new HashMap<>();

    static {
        RAW_SYNONYMS.forEach((k, v) -> SYNONYMS.computeIfAbsent(stem(k), x -> new ArrayList<>())
                .addAll(v.stream().map(ClauseSearch::stem).toList()));
    }

    private ClauseSearch() {}

    static List<Clause> top(List<Clause> clauses, String question, int limit) {
        Set<String> query = new HashSet<>();
        for (String stem : stems(question)) {
            query.add(stem);
            query.addAll(SYNONYMS.getOrDefault(stem, List.of()));
        }
        if (query.isEmpty() || clauses.isEmpty()) {
            return List.of();
        }
        List<List<String>> docs = clauses.stream().map(c -> stems(c.text())).toList();
        double avg = docs.stream().mapToInt(List::size).average().orElse(1);
        Map<String, Integer> df = new HashMap<>();
        for (List<String> d : docs) {
            new HashSet<>(d).forEach(t -> df.merge(t, 1, Integer::sum));
        }
        record Scored(Clause clause, double score) {}
        List<Scored> scored = new ArrayList<>();
        for (int i = 0; i < clauses.size(); i++) {
            List<String> d = docs.get(i);
            Map<String, Integer> tf = new HashMap<>();
            d.forEach(t -> tf.merge(t, 1, Integer::sum));
            double score = 0;
            for (String q : query) {
                int f = tf.getOrDefault(q, 0);
                if (f == 0) {
                    continue;
                }
                int n = df.getOrDefault(q, 0);
                double idf = Math.log(1 + (clauses.size() - n + 0.5) / (n + 0.5));
                score += idf * f * 2.2 / (f + 1.2 * (0.25 + 0.75 * d.size() / avg));
            }
            if (score > 0) {
                scored.add(new Scored(clauses.get(i), score));
            }
        }
        return scored.stream().sorted(Comparator.comparingDouble(Scored::score).reversed()).limit(limit)
                .map(Scored::clause).sorted(Comparator.comparingInt(Clause::ordinal)).toList();
    }

    static List<String> stems(String text) {
        List<String> out = new ArrayList<>();
        for (String w : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (w.length() < 2 || STOP.contains(w)) {
                continue;
            }
            out.add(stem(w));
        }
        return out;
    }

    /** A crude suffix stripper; enough to match "vacating" with "vacate" and "refunded" with "refund". */
    static String stem(String w) {
        for (String suffix : List.of("ational", "ations", "ation", "ingly", "ments", "ment", "ness", "ings", "ing", "ies", "ied",
                "ers", "ed", "es", "er", "ly", "s", "e")) {
            if (w.length() - suffix.length() >= 3 && w.endsWith(suffix)) {
                String base = w.substring(0, w.length() - suffix.length());
                return base.length() > 5 ? base.substring(0, 6) : base;
            }
        }
        return w.length() > 5 ? w.substring(0, 6) : w;
    }
}
