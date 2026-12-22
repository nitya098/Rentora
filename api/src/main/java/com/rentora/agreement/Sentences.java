package com.rentora.agreement;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Splits clause text into sentences without breaking at "Rs.", "Mr.", "No." and similar abbreviations. */
final class Sentences {

    private static final Set<String> ABBREVIATIONS = Set.of("rs", "mr", "mrs", "ms", "dr", "no", "smt", "shri", "st", "pvt",
            "ltd", "m/s", "sq", "ft", "nos", "viz", "etc", "i.e", "e.g", "w.e.f", "approx");

    private Sentences() {}

    static List<String> of(String text) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '.' || c == ';' || c == '?' || c == '!') && i + 1 < text.length() && text.charAt(i + 1) == ' ') {
                if (c == '.' && abbreviationBefore(text, i)) {
                    continue;
                }
                int next = i + 2;
                if (next < text.length() && !Character.isUpperCase(text.charAt(next)) && text.charAt(next) != '(') {
                    continue;
                }
                add(out, text.substring(start, i + 1));
                start = i + 1;
            }
        }
        add(out, text.substring(start));
        return out;
    }

    private static boolean abbreviationBefore(String text, int dot) {
        int s = dot;
        while (s > 0 && !Character.isWhitespace(text.charAt(s - 1)) && text.charAt(s - 1) != '(') {
            s--;
        }
        String word = text.substring(s, dot).toLowerCase();
        return ABBREVIATIONS.contains(word) || (word.length() == 1 && Character.isLetter(word.charAt(0)));
    }

    private static void add(List<String> out, String sentence) {
        String s = sentence.strip();
        if (!s.isEmpty()) {
            out.add(s);
        }
    }
}
