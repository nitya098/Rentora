package com.rentora.agreement;

import com.rentora.agreement.Analysis.Point;
import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Checks every item against the agreement text: the quoted evidence must appear (ignoring case, spacing and
 * quote styles) in one of the cited clauses, and a number must actually be stated there. This is what stops
 * an AI model's invented or misplaced claims from being shown as fact.
 */
public final class CitationVerifier {

    private final Map<Integer, List<String>> texts;
    private final Long rentPaise;

    /** Clause text as the reader saw it; redacted copies are accepted too, since that is what an AI model sees. */
    public CitationVerifier(List<Clause> clauses, Long rentPaise) {
        this.texts = clauses.stream().collect(Collectors.toMap(Clause::ordinal,
                c -> List.of(c.text(), Redactor.redact(c.text())), (a, b) -> a));
        this.rentPaise = rentPaise;
    }

    public Analysis verify(Analysis analysis) {
        return new Analysis(analysis.engine(), analysis.model(),
                map(analysis.summary(), p -> new Point(p.text(), p.evidence(), p.citations(), quoted(p.evidence(), p.citations()))),
                map(analysis.terms(), t -> t.withVerified(quoted(t.evidence(), t.citations()) && stated(t))),
                map(analysis.watchOuts(), w -> w.withVerified(quoted(w.evidence(), w.citations()))),
                analysis.notes());
    }

    public boolean quoted(String evidence, List<Integer> citations) {
        if (evidence == null || evidence.isBlank() || citations == null || citations.isEmpty()) {
            return false;
        }
        List<String> parts = new ArrayList<>();
        for (String part : evidence.split("\\.\\.\\.|…")) {
            String n = normalize(part);
            if (n.length() >= 4) {
                parts.add(n);
            }
        }
        if (parts.isEmpty()) {
            return false;
        }
        return cited(citations).stream().map(CitationVerifier::normalize)
                .anyMatch(text -> parts.stream().allMatch(text::contains));
    }

    /** For numeric terms: is the number written in a cited clause? */
    boolean stated(Term term) {
        if (term.key().unit() == TermKey.Unit.TEXT) {
            return true;
        }
        for (String text : cited(term.citations())) {
            if (stated(term, text)) {
                return true;
            }
        }
        return false;
    }

    private boolean stated(Term term, String text) {
        return switch (term.key().unit()) {
            case PAISE -> term.amount() != null && (TextFacts.money(text).stream().anyMatch(m -> m.paise() == term.amount())
                    || monthsOfRent(term.amount(), text));
            case DAYS -> term.amount() != null && TextFacts.spans(text).stream().anyMatch(s -> s.days() == term.amount());
            case MONTHS -> term.amount() != null && TextFacts.spans(text).stream().anyMatch(s -> s.months() == term.amount());
            case DAY_OF_MONTH -> term.amount() != null && (TextFacts.dueDays(text).contains(term.amount().intValue())
                    || Pattern.compile("\\b" + term.amount() + "\\s*(?:st|nd|rd|th)\\b", Pattern.CASE_INSENSITIVE).matcher(text).find());
            case BASIS_POINTS -> term.amount() != null && TextFacts.percents(text).contains(term.amount());
            case DATE -> term.date() != null && TextFacts.dates(text).stream().anyMatch(d -> d.date().equals(term.date()));
            case TEXT -> true;
        };
    }

    private static final Pattern MONTHS_RENT = Pattern.compile(
            "(\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\\s*(?:\\(\\d{1,2}\\)\\s*)?months?['’]?s?\\s+(?:of\\s+(?:the\\s+)?(?:monthly\\s+)?)?rent",
            Pattern.CASE_INSENSITIVE);

    private boolean monthsOfRent(long amount, String text) {
        if (rentPaise == null || rentPaise <= 0) {
            return false;
        }
        Matcher m = MONTHS_RENT.matcher(text);
        while (m.find()) {
            if (TextFacts.number(m.group(1)) * rentPaise == amount) {
                return true;
            }
        }
        return false;
    }

    private List<String> cited(List<Integer> citations) {
        List<String> out = new ArrayList<>();
        for (Integer c : citations) {
            List<String> t = c == null ? null : texts.get(c);
            if (t != null) {
                out.addAll(t);
            }
        }
        return out;
    }

    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[‘’`´]", "'")
                .replaceAll("[“”]", "\"")
                .replaceAll("[‐‑‒–—]", "-")
                .replaceAll("\\s+", " ")
                .replaceAll("^[\\s\"'.,;:()\\[\\]-]+|[\\s\"'.,;:()\\[\\]-]+$", "");
    }

    private static <T> List<T> map(List<T> items, Function<T, T> f) {
        return items == null ? List.of() : items.stream().map(f).toList();
    }
}
