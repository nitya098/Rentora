package com.rentora.agreement;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits agreement text into clauses that can be cited. Numbered clauses ("1.", "2)", "3.1", "Clause 4")
 * start a new piece, and so do blank lines. Tiny unnumbered fragments (titles) are merged into the next piece and very long
 * ones are split at sentence ends, so each citation points at a readable passage.
 */
public final class ClauseSplitter {

    static final int MIN_CHARS = 40;
    static final int MAX_CHARS = 1_200;

    private static final Pattern NUMBERED = Pattern.compile(
            "^\\s*(?:(?:clause|article|section)\\s+)?(\\d{1,2}(?:\\.\\d{1,2})*)\\s*[.):-]\\s+\\S", Pattern.CASE_INSENSITIVE);

    private ClauseSplitter() {}

    /** One entry per page, in order. */
    public static List<Clause> split(List<String> pages) {
        List<Piece> pieces = new ArrayList<>();
        Piece current = null;
        for (int p = 0; p < pages.size(); p++) {
            for (String rawLine : pages.get(p).split("\\R")) {
                String line = rawLine.strip();
                if (line.isEmpty()) {
                    if (current != null) {
                        pieces.add(current);
                        current = null;
                    }
                    continue;
                }
                Matcher m = NUMBERED.matcher(line);
                if (m.find()) {
                    if (current != null) {
                        pieces.add(current);
                    }
                    current = new Piece(m.group(1), p + 1);
                } else if (current == null) {
                    current = new Piece(null, p + 1);
                }
                current.append(line);
            }
        }
        if (current != null) {
            pieces.add(current);
        }

        List<Clause> clauses = new ArrayList<>();
        String carry = "";
        int carryPage = 0;
        for (Piece piece : pieces) {
            String text = (carry.isEmpty() ? "" : carry + " ") + piece.text();
            int page = carry.isEmpty() ? piece.page : carryPage;
            if (piece.number == null && text.length() < MIN_CHARS && piece != pieces.get(pieces.size() - 1)) {
                carry = text;
                carryPage = page;
                continue;
            }
            carry = "";
            for (String part : limit(text)) {
                int ordinal = clauses.size() + 1;
                clauses.add(new Clause(ordinal, piece.number == null ? "Paragraph " + ordinal : "Clause " + piece.number, page, part));
            }
        }
        if (!carry.isEmpty()) {
            clauses.add(new Clause(clauses.size() + 1, "Paragraph " + (clauses.size() + 1), carryPage, carry));
        }
        return clauses;
    }

    /** Splits text longer than {@link #MAX_CHARS} at sentence ends. */
    static List<String> limit(String text) {
        List<String> parts = new ArrayList<>();
        String rest = text;
        while (rest.length() > MAX_CHARS) {
            int cut = rest.lastIndexOf(". ", MAX_CHARS);
            if (cut < MAX_CHARS / 2) {
                cut = rest.lastIndexOf(' ', MAX_CHARS);
            }
            if (cut <= 0) {
                cut = MAX_CHARS;
            }
            parts.add(rest.substring(0, cut + 1).strip());
            rest = rest.substring(cut + 1).strip();
        }
        if (!rest.isEmpty()) {
            parts.add(rest);
        }
        return parts;
    }

    private static final class Piece {
        final String number;
        final int page;
        final StringBuilder text = new StringBuilder();

        Piece(String number, int page) {
            this.number = number;
            this.page = page;
        }

        void append(String line) {
            int n = text.length();
            // "refund-" + "able" at a line break is one word.
            if (n > 1 && text.charAt(n - 1) == '-' && Character.isLowerCase(text.charAt(n - 2)) && Character.isLowerCase(line.charAt(0))) {
                text.setLength(n - 1);
            } else if (n > 0) {
                text.append(' ');
            }
            text.append(line);
        }

        String text() {
            return text.toString().replaceAll("\\s+", " ").strip();
        }
    }
}
