package com.rentora.agreement;

import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Combines a verified AI reading with the built-in reader's. Per term, a verified AI value wins; otherwise a
 * built-in value (always backed by a quote) is used; an unverified AI value is kept only when nothing else
 * was found, and is shown with a warning. Built-in watch-outs the AI missed are added.
 */
final class Merger {

    private Merger() {}

    private static boolean sameValue(Term a, Term b) {
        return Objects.equals(a.amount(), b.amount()) && Objects.equals(a.date(), b.date());
    }

    private static String cite(Term t) {
        return t.citations().stream().map(String::valueOf).collect(Collectors.joining(", "));
    }

    static Analysis merge(Analysis ai, Analysis rules) {
        Map<TermKey, Term> aiTerms = new EnumMap<>(TermKey.class);
        for (Term t : ai.terms()) {
            Term existing = aiTerms.get(t.key());
            if (existing == null || (!existing.verified() && t.verified())) {
                aiTerms.put(t.key(), t);
            }
        }
        Map<TermKey, Term> ruleTerms = new EnumMap<>(TermKey.class);
        rules.terms().stream().filter(Term::verified).forEach(t -> ruleTerms.put(t.key(), t));

        List<Term> terms = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        for (TermKey key : TermKey.values()) {
            Term a = aiTerms.get(key);
            Term r = ruleTerms.get(key);
            if (a != null && a.verified() && r != null && !sameValue(a, r)) {
                // Both are quoted from the text but disagree: show the built-in reading and point at both clauses.
                terms.add(r);
                conflicts.add(key.label() + ": the agreement mentions both " + TermFormat.value(r) + " (clause " + cite(r) + ") and "
                        + TermFormat.value(a) + " (clause " + cite(a) + "). Check which one applies.");
            } else if (a != null && a.verified()) {
                terms.add(a);
            } else if (r != null) {
                terms.add(r);
            } else if (a != null) {
                terms.add(a);
            }
        }

        List<WatchOut> watchOuts = new ArrayList<>(ai.watchOuts());
        Set<WatchOutCode> seen = new LinkedHashSet<>();
        ai.watchOuts().stream().filter(WatchOut::verified).forEach(w -> seen.add(w.code()));
        for (WatchOut w : rules.watchOuts()) {
            if (!seen.contains(w.code())) {
                watchOuts.removeIf(x -> x.code() == w.code() && !x.verified());
                watchOuts.add(w);
                seen.add(w.code());
            }
        }

        List<String> notes = new ArrayList<>(conflicts);
        notes.addAll(ai.notes());
        rules.notes().stream().filter(n -> n.startsWith(RuleReader.INSTRUCTIONS_NOTE_START)).forEach(notes::add);
        return new Analysis(ai.engine(), ai.model(), ai.summary().isEmpty() ? rules.summary() : ai.summary(), terms, watchOuts, notes);
    }
}
