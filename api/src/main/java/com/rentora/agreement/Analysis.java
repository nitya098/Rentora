package com.rentora.agreement;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What Rentora found in an agreement. Every item cites clause numbers ({@code [C3]} is clause 3) and quotes the
 * words it relies on. {@code verified} means the quote was found in a cited clause and, for numbers, that the
 * number itself appears there. Unverified items are shown with a warning, never as fact.
 *
 * @param engine {@code rules} (Rentora's built-in reader) or {@code ai}
 * @param model the AI model used, if any
 * @param notes things worth knowing that no single clause says, such as a missing refund deadline
 */
public record Analysis(
        String engine,
        String model,
        List<Point> summary,
        List<Term> terms,
        List<WatchOut> watchOuts,
        List<String> notes) {

    public record Point(String text, @Nullable String evidence, List<Integer> citations, boolean verified) {}

    /**
     * {@code amount} holds numeric terms in the key's unit (paise, days, months, basis points, day of month);
     * {@code date} holds dates. {@code summary} is a plain-language explanation.
     */
    public record Term(TermKey key, Long amount, LocalDate date, String summary, String evidence, List<Integer> citations,
            boolean verified) {

        Term withVerified(boolean value) {
            return new Term(key, amount, date, summary, evidence, citations, value);
        }
    }

    public enum Severity {
        INFO,
        CAUTION,
        WARNING
    }

    public record WatchOut(WatchOutCode code, String title, String explanation, Severity severity, @Nullable String evidence,
            List<Integer> citations, boolean verified) {

        WatchOut withVerified(boolean value) {
            return new WatchOut(code, title, explanation, severity, evidence, citations, value);
        }
    }
}
