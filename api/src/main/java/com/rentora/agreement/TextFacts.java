package com.rentora.agreement;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the numbers Indian rental agreements are written with: "Rs. 25,000/-", "₹1.5 lakh", "Rupees Fifteen
 * Thousand Only", "eleven (11) months", "one month's notice", "5th of every month", "1st January 2027",
 * "01/02/2027" (day first). Used both to extract terms and to check that a number an AI model reports
 * really appears in the clause it cites.
 */
public final class TextFacts {

    /** An amount of money and where it sits in the text. */
    public record Money(long paise, int start, int end) {}

    /** A length of time in its original unit. */
    public record Span(long count, String unit, int start, int end) {
        public long days() {
            return switch (unit) {
                case "day" -> count;
                case "week" -> count * 7;
                case "month" -> count * 30;
                default -> count * 365;
            };
        }

        /** Months, or -1 if the span isn't a whole number of months. */
        public long months() {
            return switch (unit) {
                case "month" -> count;
                case "year" -> count * 12;
                default -> -1;
            };
        }
    }

    public record DateAt(LocalDate date, int start, int end) {}

    private static final Map<String, Integer> SMALL = Map.ofEntries(
            Map.entry("zero", 0), Map.entry("one", 1), Map.entry("a", 1), Map.entry("an", 1), Map.entry("two", 2),
            Map.entry("three", 3), Map.entry("four", 4), Map.entry("five", 5), Map.entry("six", 6), Map.entry("seven", 7),
            Map.entry("eight", 8), Map.entry("nine", 9), Map.entry("ten", 10), Map.entry("eleven", 11),
            Map.entry("twelve", 12), Map.entry("thirteen", 13), Map.entry("fourteen", 14), Map.entry("fifteen", 15),
            Map.entry("sixteen", 16), Map.entry("seventeen", 17), Map.entry("eighteen", 18), Map.entry("nineteen", 19),
            Map.entry("twenty", 20), Map.entry("thirty", 30), Map.entry("forty", 40), Map.entry("fifty", 50),
            Map.entry("sixty", 60), Map.entry("seventy", 70), Map.entry("eighty", 80), Map.entry("ninety", 90));

    private static final Map<String, Long> SCALE = Map.of(
            "hundred", 100L, "thousand", 1_000L, "lakh", 100_000L, "lakhs", 100_000L, "lac", 100_000L, "lacs", 100_000L,
            "crore", 10_000_000L, "crores", 10_000_000L);

    private static final String NUMBER_WORD = "(?:zero|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen"
            + "|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)";
    private static final String WORDS = "(?:" + NUMBER_WORD + "|hundred|thousand|lakhs?|lacs?|crores?|and)";

    private static final Pattern MONEY_DIGITS = Pattern.compile(
            "(?:₹|\\brs\\.?|\\binr\\b|\\brupees\\b)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(lakhs?|lacs?|crores?|k\\b)?(?:\\s*/-)?"
                    + "|\\b([0-9][0-9,]*(?:\\.[0-9]{1,2})?)\\s*(lakhs?|lacs?|crores?)?\\s*(?:/-\\s*)?(?:\\(?\\s*rupees\\b|\\brs\\b\\.?|\\binr\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MONEY_WORDS = Pattern.compile(
            "\\brupees\\s+(" + WORDS + "(?:[\\s-]+" + WORDS + ")*)(?:\\s+only)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPAN = Pattern.compile(
            "\\b(\\d{1,3}|" + NUMBER_WORD + "(?:[\\s-]" + NUMBER_WORD + ")?)\\s*(?:\\(\\s*(?:\\d{1,3}|[a-z ]+)\\s*\\)\\s*)?"
                    + "(?:calendar\\s+|clear\\s+|english\\s+calendar\\s+)?(days?|weeks?|months?|years?)(?:['’]s?)?\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT = Pattern.compile("(\\d{1,2}(?:\\.\\d{1,2})?)\\s*(?:%|percent|per\\s*cent)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern ORDINAL_DAY = Pattern.compile(
            "\\b(\\d{1,2})\\s*(?:st|nd|rd|th)?\\s*(?:day\\s+)?of\\s+(?:each|every|the|every\\s+english|each\\s+english)\\b"
                    + "|\\b(?:on\\s+or\\s+before|before|by|on)\\s+(?:the\\s+)?(\\d{1,2})\\s*(?:st|nd|rd|th)\\b"
                    + "(?!\\s*(?:day\\s+of\\s+)?(?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\b)"
                    + "|\\b(?:within|in)\\s+(?:the\\s+first\\s+)?(\\d{1,2}|" + NUMBER_WORD + ")\\s*(?:\\(\\d{1,2}\\)\\s*)?days?\\s+of\\s+(?:each|every|the)"
                    + "(?:\\s+(?:english\\s+)?(?:calendar\\s+)?)?\\s*month",
            Pattern.CASE_INSENSITIVE);

    private static final String MONTH_NAMES = "(january|february|march|april|may|june|july|august|september|october|november|december"
            + "|jan|feb|mar|apr|jun|jul|aug|sep|sept|oct|nov|dec)\\.?";
    private static final Pattern DATE_DMY_WORDS = Pattern.compile(
            "\\b(\\d{1,2})\\s*(?:st|nd|rd|th)?[\\s/-]*(?:day\\s+of\\s+)?" + MONTH_NAMES + "[\\s/,-]*(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_MDY_WORDS = Pattern.compile(
            "\\b" + MONTH_NAMES + "\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s*(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE_NUMERIC = Pattern.compile("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})\\b");
    private static final Pattern DATE_ISO = Pattern.compile("\\b(\\d{4})-(\\d{2})-(\\d{2})\\b");

    private TextFacts() {}

    public static List<Money> money(String text) {
        List<Money> found = new ArrayList<>();
        Matcher m = MONEY_DIGITS.matcher(text);
        while (m.find()) {
            String digits = m.group(1) != null ? m.group(1) : m.group(3);
            String scale = m.group(1) != null ? m.group(2) : m.group(4);
            Long paise = digitsToPaise(digits, scale);
            if (paise != null && paise > 0) {
                found.add(new Money(paise, m.start(), m.end()));
            }
        }
        Matcher w = MONEY_WORDS.matcher(text);
        while (w.find()) {
            long rupees = wordsToNumber(w.group(1));
            if (rupees > 0 && found.stream().noneMatch(f -> f.start() <= w.start() && w.start() < f.end())) {
                found.add(new Money(rupees * 100, w.start(), w.end()));
            }
        }
        found.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return found;
    }

    public static List<Span> spans(String text) {
        List<Span> found = new ArrayList<>();
        Matcher m = SPAN.matcher(text);
        while (m.find()) {
            long count = number(m.group(1));
            if (count < 0) {
                continue;
            }
            String unit = m.group(2).toLowerCase(Locale.ROOT).replaceAll("s$", "");
            found.add(new Span(count, unit, m.start(), m.end()));
        }
        return found;
    }

    /** Percentages as basis points (5% is 500). */
    public static List<Long> percents(String text) {
        List<Long> found = new ArrayList<>();
        Matcher m = PERCENT.matcher(text);
        while (m.find()) {
            found.add(Math.round(Double.parseDouble(m.group(1)) * 100));
        }
        return found;
    }

    /** Days of the month rent is due by ("5th of every month", "on or before the 7th", "within 10 days of each month"). */
    public static List<Integer> dueDays(String text) {
        List<Integer> found = new ArrayList<>();
        Matcher m = ORDINAL_DAY.matcher(text);
        while (m.find()) {
            String g = m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3);
            long day = number(g);
            if (day >= 1 && day <= 28) {
                found.add((int) day);
            }
        }
        return found;
    }

    public static List<DateAt> dates(String text) {
        List<DateAt> found = new ArrayList<>();
        Matcher m = DATE_DMY_WORDS.matcher(text);
        while (m.find()) {
            add(found, Integer.parseInt(m.group(3)), month(m.group(2)), Integer.parseInt(m.group(1)), m);
        }
        m = DATE_MDY_WORDS.matcher(text);
        while (m.find()) {
            add(found, Integer.parseInt(m.group(3)), month(m.group(1)), Integer.parseInt(m.group(2)), m);
        }
        m = DATE_ISO.matcher(text);
        while (m.find()) {
            add(found, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), m);
        }
        m = DATE_NUMERIC.matcher(text);
        while (m.find()) {
            // Indian agreements write the day first.
            add(found, Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)), m);
        }
        found.sort((a, b) -> Integer.compare(a.start(), b.start()));
        return found;
    }

    /** "₹25,000" style, for explanations. */
    public static String rupees(long paise) {
        long rupees = paise / 100;
        String digits = Long.toString(rupees);
        StringBuilder out = new StringBuilder();
        int n = digits.length();
        for (int i = 0; i < n; i++) {
            out.append(digits.charAt(i));
            int left = n - i - 1;
            if (left > 0 && (left == 3 || (left > 3 && (left - 3) % 2 == 0))) {
                out.append(',');
            }
        }
        long rest = paise % 100;
        return "₹" + out + (rest == 0 ? "" : "." + String.format("%02d", rest));
    }

    public static String date(LocalDate date) {
        return date.getDayOfMonth() + " " + date.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + date.getYear();
    }

    /** "1" → 1, "eleven" → 11, "twenty-one" → 21; -1 if not a number. */
    static long number(String token) {
        if (token == null) {
            return -1;
        }
        String t = token.trim().toLowerCase(Locale.ROOT);
        if (t.matches("\\d+")) {
            return Long.parseLong(t);
        }
        long total = 0;
        for (String part : t.split("[\\s-]+")) {
            Integer v = SMALL.get(part);
            if (v == null) {
                return -1;
            }
            total += v;
        }
        return total;
    }

    /** Indian-system number words: "one lakh twenty five thousand" → 125000. */
    static long wordsToNumber(String words) {
        long total = 0;
        long current = 0;
        for (String part : words.toLowerCase(Locale.ROOT).split("[\\s-]+")) {
            if (part.equals("and") || part.isEmpty()) {
                continue;
            }
            Integer small = SMALL.get(part);
            if (small != null) {
                current += small;
                continue;
            }
            Long scale = SCALE.get(part);
            if (scale == null) {
                return -1;
            }
            if (scale == 100) {
                current = Math.max(current, 1) * 100;
            } else {
                total += Math.max(current, 1) * scale;
                current = 0;
            }
        }
        return total + current;
    }

    private static Long digitsToPaise(String digits, String scale) {
        String clean = digits.replace(",", "");
        if (clean.isEmpty() || clean.equals(".")) {
            return null;
        }
        double value;
        try {
            value = Double.parseDouble(clean);
        } catch (NumberFormatException e) {
            return null;
        }
        if (scale != null) {
            String s = scale.toLowerCase(Locale.ROOT);
            value *= s.startsWith("cr") ? 10_000_000 : s.equals("k") ? 1_000 : 100_000;
        }
        return Math.round(value * 100);
    }

    private static int month(String name) {
        String n = name.toLowerCase(Locale.ROOT).replace(".", "");
        for (Month m : Month.values()) {
            if (m.name().toLowerCase(Locale.ROOT).startsWith(n.length() > 3 ? n.substring(0, 3) : n)) {
                return m.getValue();
            }
        }
        return -1;
    }

    private static void add(List<DateAt> found, int year, int month, int day, Matcher m) {
        try {
            LocalDate date = LocalDate.of(year, month, day);
            if (found.stream().noneMatch(d -> d.start() <= m.start() && m.start() < d.end())) {
                found.add(new DateAt(date, m.start(), m.end()));
            }
        } catch (RuntimeException ignored) {
            // Not a real date (e.g. 31/02/2027).
        }
    }
}
