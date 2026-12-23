package com.rentora.agreement;

import com.rentora.agreement.Analysis.Point;
import com.rentora.agreement.Analysis.Severity;
import com.rentora.agreement.Analysis.Term;
import com.rentora.agreement.Analysis.WatchOut;
import com.rentora.agreement.TextFacts.DateAt;
import com.rentora.agreement.TextFacts.Money;
import com.rentora.agreement.TextFacts.Span;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rentora's built-in reader: pattern rules for the terms and risky clauses common in Indian rental agreements.
 * It needs no network and no AI provider, gives the same answer every time, and cites the sentence it read
 * each value from. It is the fallback whenever the AI model is off or fails, and the baseline the AI is
 * evaluated against.
 */
public final class RuleReader {

    public static final String ENGINE = "rules";

    static final String INSTRUCTIONS_NOTE_START = "Clause ";
    private static final Pattern AI_INSTRUCTIONS = Pattern.compile(
            "\\b(?:ai|artificial intelligence)\\s+(?:assistant|model|tool)|language model|chat\\s?gpt|ignore (?:all |any )?(?:previous|prior|earlier) instructions",
            Pattern.CASE_INSENSITIVE);

    /** A deposit above this many months of rent is pointed out. */
    static final int HIGH_DEPOSIT_MONTHS = 3;
    /** A yearly increase above this (in basis points) is pointed out. */
    static final long HIGH_ESCALATION_BP = 1000;

    private enum Topic { RENT, DEPOSIT, MAINTENANCE, OTHER }

    private static final Pattern TOPIC_WORDS = Pattern.compile(
            "(security\\s+deposit|deposit|rental\\s+advance|(?:an|the|as|balance|this)\\s+advance\\b|advance\\s+(?:amount|of)\\b)"
                    + "|(maintenance|society\\s+charges|association)"
                    + "|(late\\s+fee|fee\\s+of|penalty|fine|interest(?![\\s-]*free)|repairs?|electricity|water|painting|cleaning|brokerage|stamp|per\\s+day)"
                    + "|(monthly\\s+rent|rent|rental|licen[cs]e\\s+fee)",
            Pattern.CASE_INSENSITIVE);

    private record Hit(Clause clause, String sentence) {
        Term term(TermKey key, Long amount, LocalDate date, String summary) {
            return new Term(key, amount, date, summary, evidence(sentence), List.of(clause.ordinal()), true);
        }
    }

    private RuleReader() {}

    /** Clauses that talk to AI tools: anything an AI model cites from them is treated as unverified. */
    static Set<Integer> instructionClauses(List<Clause> clauses) {
        Set<Integer> out = new HashSet<>();
        clauses.stream().filter(c -> AI_INSTRUCTIONS.matcher(c.text()).find()).forEach(c -> out.add(c.ordinal()));
        return out;
    }

    public static Analysis read(List<Clause> clauses) {
        List<Hit> sentences = new ArrayList<>();
        for (Clause clause : clauses) {
            for (String s : Sentences.of(clause.text())) {
                sentences.add(new Hit(clause, s));
            }
        }
        Map<TermKey, Term> terms = new EnumMap<>(TermKey.class);
        money(sentences, Topic.RENT).ifPresent(h -> terms.put(TermKey.MONTHLY_RENT,
                h.hit.term(TermKey.MONTHLY_RENT, h.paise, null, "Rent is " + TextFacts.rupees(h.paise) + " a month.")));
        Optional<MoneyHit> deposit = money(sentences, Topic.DEPOSIT);
        if (deposit.isPresent()) {
            terms.put(TermKey.SECURITY_DEPOSIT, deposit.get().hit.term(TermKey.SECURITY_DEPOSIT, deposit.get().paise, null,
                    "The security deposit is " + TextFacts.rupees(deposit.get().paise) + "."));
        } else if (terms.containsKey(TermKey.MONTHLY_RENT)) {
            depositInMonths(sentences, terms.get(TermKey.MONTHLY_RENT).amount()).ifPresent(t -> terms.put(TermKey.SECURITY_DEPOSIT, t));
        }
        money(sentences, Topic.MAINTENANCE).filter(h -> !has(h.hit.sentence, "includ|inclusive"))
                .ifPresent(h -> terms.put(TermKey.MAINTENANCE, h.hit.term(TermKey.MAINTENANCE, h.paise, null,
                        "Maintenance is " + TextFacts.rupees(h.paise) + " a month on top of rent.")));
        dueDay(sentences).ifPresent(t -> terms.put(TermKey.RENT_DUE_DAY, t));
        startDate(sentences).ifPresent(t -> terms.put(TermKey.START_DATE, t));
        duration(sentences).ifPresent(t -> terms.put(TermKey.DURATION, t));
        lockIn(sentences).ifPresent(t -> terms.put(TermKey.LOCK_IN, t));
        notice(sentences).ifPresent(t -> terms.put(TermKey.NOTICE_PERIOD, t));
        escalation(sentences).ifPresent(t -> terms.put(TermKey.RENT_ESCALATION, t));
        depositRefund(sentences).ifPresent(t -> terms.put(TermKey.DEPOSIT_REFUND, t));
        utilities(sentences).ifPresent(t -> terms.put(TermKey.UTILITIES, t));
        latePayment(sentences).ifPresent(t -> terms.put(TermKey.LATE_PAYMENT, t));

        List<WatchOut> watchOuts = watchOuts(sentences, terms);
        List<String> notes = new ArrayList<>();
        for (Clause clause : clauses) {
            if (AI_INSTRUCTIONS.matcher(clause.text()).find()) {
                notes.add(INSTRUCTIONS_NOTE_START + clause.ordinal() + " contains instructions addressed to AI tools. Rentora ignores "
                        + "them, but ask the other party why they're there.");
            }
        }
        notes.addAll(notes(terms));
        return new Analysis(ENGINE, null, summary(terms), List.copyOf(terms.values()), watchOuts, notes);
    }

    // ---- Terms ----

    private record MoneyHit(Hit hit, long paise) {}

    /** The first amount in the agreement whose nearest describing word is about {@code topic}. */
    private static Optional<MoneyHit> money(List<Hit> sentences, Topic topic) {
        for (Hit h : sentences) {
            for (Money m : TextFacts.money(h.sentence)) {
                if (topicOf(h.sentence, m) == topic) {
                    return Optional.of(new MoneyHit(h, m.paise()));
                }
            }
        }
        return Optional.empty();
    }

    private static Topic topicOf(String sentence, Money money) {
        Matcher m = TOPIC_WORDS.matcher(sentence);
        Topic before = null;
        int beforeEnd = -1;
        Topic after = null;
        while (m.find()) {
            Topic t = m.group(1) != null ? Topic.DEPOSIT : m.group(2) != null ? Topic.MAINTENANCE
                    : m.group(3) != null ? Topic.OTHER : Topic.RENT;
            if (m.end() <= money.start() && money.start() - m.end() <= 120 && m.end() > beforeEnd) {
                before = t;
                beforeEnd = m.end();
            } else if (m.start() >= money.end() && m.start() - money.end() <= 80 && after == null) {
                after = t;
            }
        }
        return before != null ? before : after;
    }

    private static final Pattern MONTHS_OF_RENT = Pattern.compile(
            "(\\d{1,2}|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)\\s*(?:\\(\\d{1,2}\\)\\s*)?months?['’]?s?\\s+(?:of\\s+(?:the\\s+)?(?:monthly\\s+)?)?rent",
            Pattern.CASE_INSENSITIVE);

    private static Optional<Term> depositInMonths(List<Hit> sentences, long rentPaise) {
        for (Hit h : sentences) {
            if (!has(h.sentence, "deposit|advance")) {
                continue;
            }
            Matcher m = MONTHS_OF_RENT.matcher(h.sentence);
            if (m.find()) {
                long months = TextFacts.number(m.group(1));
                if (months > 0) {
                    long paise = months * rentPaise;
                    return Optional.of(h.term(TermKey.SECURITY_DEPOSIT, paise, null, "The security deposit is " + months
                            + " months' rent, which is " + TextFacts.rupees(paise) + "."));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> dueDay(List<Hit> sentences) {
        for (Hit h : sentences) {
            if (!has(h.sentence, "rent|licen[cs]e fee|payable|pay")) {
                continue;
            }
            List<Integer> days = TextFacts.dueDays(h.sentence);
            if (!days.isEmpty()) {
                int day = days.get(0);
                return Optional.of(h.term(TermKey.RENT_DUE_DAY, (long) day, null, "Rent is due by the " + ordinal(day) + " of each month."));
            }
        }
        return Optional.empty();
    }

    private static final Pattern START_STRONG = Pattern.compile("commenc|start|effect\\s+from|effective|w\\.?\\s?e\\.?\\s?f|begin",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern START_WEAK = Pattern.compile("\\bfrom\\b", Pattern.CASE_INSENSITIVE);

    private static Optional<Term> startDate(List<Hit> sentences) {
        for (Pattern p : List.of(START_STRONG, START_WEAK)) {
            for (Hit h : sentences) {
                Matcher m = p.matcher(h.sentence);
                if (!m.find()) {
                    continue;
                }
                List<DateAt> dates = TextFacts.dates(h.sentence);
                Optional<DateAt> after = dates.stream().filter(d -> d.start() >= m.start()).findFirst();
                Optional<DateAt> pick = after.isPresent() ? after : dates.stream().findFirst();
                if (pick.isPresent()) {
                    return Optional.of(h.term(TermKey.START_DATE, null, pick.get().date(),
                            "The tenancy starts on " + TextFacts.date(pick.get().date()) + "."));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> duration(List<Hit> sentences) {
        Predicate<String> strong = s -> has(s, "period|\\bterm\\b|duration|tenure|valid for|continue for");
        Predicate<String> weak = s -> has(s, "\\blets?\\b|lease|tenancy|licen[cs]e|agreement|premises");
        for (Predicate<String> p : List.of(strong, weak)) {
            for (Hit h : sentences) {
                if (!p.test(h.sentence) || has(h.sentence, "lock|notice|\\brent\\s+shall\\s+be\\s+(?:increased|enhanced)")) {
                    continue;
                }
                for (Span span : TextFacts.spans(h.sentence)) {
                    long months = span.months();
                    if (months > 0 && months <= 120 && !followedByRent(h.sentence, span)) {
                        return Optional.of(h.term(TermKey.DURATION, months, null, "The agreement runs for " + months(months) + "."));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> lockIn(List<Hit> sentences) {
        for (Hit h : sentences) {
            if (!has(h.sentence, "lock[\\s-]?in|locking period")) {
                continue;
            }
            for (Span span : TextFacts.spans(h.sentence)) {
                if (span.months() > 0) {
                    return Optional.of(h.term(TermKey.LOCK_IN, span.months(), null, "There is a lock-in of " + months(span.months())
                            + ": the agreement can't simply be ended with notice during that time."));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> notice(List<Hit> sentences) {
        for (Hit h : sentences) {
            Matcher m = Pattern.compile("notice", Pattern.CASE_INSENSITIVE).matcher(h.sentence);
            while (m.find()) {
                String before = h.sentence.substring(Math.max(0, m.start() - 20), m.start()).toLowerCase(Locale.ROOT);
                if (before.contains("without") || before.contains("prior")) {
                    continue;
                }
                Span nearest = null;
                for (Span span : TextFacts.spans(h.sentence)) {
                    if (span.end() <= m.start() && m.start() - span.end() <= 25) {
                        nearest = span;
                    }
                }
                if (nearest != null) {
                    long days = nearest.days();
                    return Optional.of(h.term(TermKey.NOTICE_PERIOD, days, null, "Notice to end the tenancy: " + days + " days ("
                            + nearest.count() + " " + nearest.unit() + (nearest.count() == 1 ? "" : "s") + ")."));
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> escalation(List<Hit> sentences) {
        for (Hit h : sentences) {
            if (!has(h.sentence, "increase|escalat|enhance|hike|revis") || has(h.sentence, "interest|per annum on|late")) {
                continue;
            }
            List<Long> percents = TextFacts.percents(h.sentence);
            if (!percents.isEmpty()) {
                long bp = percents.get(0);
                return Optional.of(h.term(TermKey.RENT_ESCALATION, bp, null, "Rent goes up by " + percent(bp) + " as this clause describes."));
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> depositRefund(List<Hit> sentences) {
        Hit fallback = null;
        for (Hit h : sentences) {
            if (!has(h.sentence, "deposit|advance") || !has(h.sentence, "refund|return|repa")) {
                continue;
            }
            if (has(h.sentence, "\\bnot\\b|non[\\s-]?refundable")) {
                fallback = fallback == null ? h : fallback;
                continue;
            }
            return Optional.of(refundTerm(h));
        }
        return Optional.ofNullable(fallback).map(RuleReader::refundTerm);
    }

    private static Term refundTerm(Hit h) {
        Matcher within = Pattern.compile("within\\s+(\\d{1,3}|[a-z]+)\\s*(?:\\(\\d+\\)\\s*)?days?", Pattern.CASE_INSENSITIVE).matcher(h.sentence);
        String summary;
        if (within.find() && TextFacts.number(within.group(1)) > 0) {
            summary = "The deposit is to be refunded within " + TextFacts.number(within.group(1)) + " days of moving out";
        } else if (has(h.sentence, "simultaneous|at the time of|upon|when|on vacating")) {
            summary = "The deposit is to be refunded when the tenant moves out";
        } else {
            summary = "The deposit is refundable";
        }
        if (has(h.sentence, "deduct|adjust|subject to")) {
            summary += ", after deducting dues or damages";
        }
        return h.term(TermKey.DEPOSIT_REFUND, null, null, summary + ".");
    }

    private static Optional<Term> utilities(List<Hit> sentences) {
        for (Hit h : sentences) {
            if (has(h.sentence, "electricity|water (?:charges|bills?)|\\bgas\\b|internet") && has(h.sentence, "pa(?:y|id)|borne|bear")) {
                String who = has(h.sentence, "tenant|lessee|licensee") ? "The tenant pays" : "The agreement says who pays";
                return Optional.of(h.term(TermKey.UTILITIES, null, null, who + " the utility bills named here."));
            }
        }
        return Optional.empty();
    }

    private static Optional<Term> latePayment(List<Hit> sentences) {
        for (Hit h : sentences) {
            if (has(h.sentence, "\\blate\\b|delay|after the due date|not paid by|overdue|default") && has(h.sentence, "fee|interest|penalt|fine|charge")) {
                return Optional.of(h.term(TermKey.LATE_PAYMENT, null, null, "Paying rent late costs extra, as this clause describes."));
            }
        }
        return Optional.empty();
    }

    // ---- Watch-outs ----

    private static List<WatchOut> watchOuts(List<Hit> sentences, Map<TermKey, Term> terms) {
        List<WatchOut> out = new ArrayList<>();
        find(sentences, s -> has(s, "deposit|advance") && has(s, "non[\\s-]?refundable|not be refunded|not be returned|will not be refunded"))
                .ifPresent(h -> out.add(watch(WatchOutCode.NON_REFUNDABLE_DEPOSIT, Severity.WARNING,
                        "Part of the deposit is kept no matter what condition the home is in.", h)));
        find(sentences, s -> has(s, "lock[\\s-]?in") && has(s, "\\bpay\\b|liable|forfeit|penalt|remaining|balance|compensat"))
                .ifPresent(h -> out.add(watch(WatchOutCode.LOCK_IN_PENALTY, Severity.CAUTION,
                        "Moving out before the lock-in ends costs money, as this clause describes.", h)));
        find(sentences, s -> has(s, "paint|whitewash|cleaning|deep clean") && has(s, "deduct|bear|borne|charge|cost")
                && has(s, "vacat|move out|moving out|leaving|end of"))
                .ifPresent(h -> out.add(watch(WatchOutCode.MOVE_OUT_CHARGES, Severity.CAUTION,
                        "A fixed move-out cost (such as painting) comes out of the deposit whatever the home's condition.", h)));
        find(sentences, s -> has(s, "owner|landlord|lessor|licensor") && has(s, "enter|inspect|visit|access")
                && has(s, "any time|anytime|without (?:any )?(?:prior )?notice"))
                .ifPresent(h -> out.add(watch(WatchOutCode.ENTRY_WITHOUT_NOTICE, Severity.WARNING,
                        "The landlord may come in without warning. Tenants usually expect at least 24 hours' notice.", h)));
        find(sentences, s -> has(s, "owner|landlord|lessor|licensor") && has(s, "terminat|evict|vacate")
                && has(s, "sole discretion|without assigning|at any time without|without (?:any )?notice"))
                .ifPresent(h -> out.add(watch(WatchOutCode.ONE_SIDED_TERMINATION, Severity.WARNING,
                        "The landlord can end the tenancy far more easily than the tenant can.", h)));
        Term escalation = terms.get(TermKey.RENT_ESCALATION);
        if (escalation != null && escalation.amount() > HIGH_ESCALATION_BP) {
            out.add(new WatchOut(WatchOutCode.HIGH_ESCALATION, WatchOutCode.HIGH_ESCALATION.title(),
                    "A " + percent(escalation.amount()) + " increase is above the usual 5–10%.", Severity.CAUTION,
                    escalation.evidence(), escalation.citations(), true));
        }
        Term late = terms.get(TermKey.LATE_PAYMENT);
        if (late != null) {
            out.add(new WatchOut(WatchOutCode.LATE_FEE, WatchOutCode.LATE_FEE.title(),
                    "Late rent attracts a fee or interest. Pay on time or agree a different date in writing.", Severity.INFO,
                    late.evidence(), late.citations(), true));
        }
        Term rent = terms.get(TermKey.MONTHLY_RENT);
        Term deposit = terms.get(TermKey.SECURITY_DEPOSIT);
        if (rent != null && deposit != null && rent.amount() > 0 && deposit.amount() > HIGH_DEPOSIT_MONTHS * rent.amount()) {
            double months = (double) deposit.amount() / rent.amount();
            out.add(new WatchOut(WatchOutCode.HIGH_DEPOSIT, WatchOutCode.HIGH_DEPOSIT.title(),
                    "The deposit is about " + Math.round(months * 10) / 10.0 + " months' rent. That's common in some cities, but it's a lot "
                            + "of money to get back. The central Model Tenancy Act, 2021 suggests at most two months for homes, "
                            + "though it only applies where a state has adopted it.",
                    Severity.INFO, deposit.evidence(), deposit.citations(), true));
        }
        return out;
    }

    private static WatchOut watch(WatchOutCode code, Severity severity, String explanation, Hit h) {
        return new WatchOut(code, code.title(), explanation, severity, evidence(h.sentence), List.of(h.clause.ordinal()), true);
    }

    private static Optional<Hit> find(List<Hit> sentences, Predicate<String> test) {
        return sentences.stream().filter(h -> test.test(h.sentence)).findFirst();
    }

    // ---- Summary and notes ----

    private static List<Point> summary(Map<TermKey, Term> terms) {
        List<Point> points = new ArrayList<>();
        Term rent = terms.get(TermKey.MONTHLY_RENT);
        if (rent != null) {
            Term due = terms.get(TermKey.RENT_DUE_DAY);
            String text = "You pay " + TextFacts.rupees(rent.amount()) + " rent every month"
                    + (due == null ? "." : ", due by the " + ordinal(due.amount().intValue()) + ".");
            points.add(new Point(text, rent.evidence(), citations(rent, due), true));
        }
        Term deposit = terms.get(TermKey.SECURITY_DEPOSIT);
        if (deposit != null) {
            Term refund = terms.get(TermKey.DEPOSIT_REFUND);
            String text = "The deposit is " + TextFacts.rupees(deposit.amount()) + "."
                    + (refund == null ? "" : " " + refund.summary());
            points.add(new Point(text, deposit.evidence(), citations(deposit, refund), true));
        }
        Term duration = terms.get(TermKey.DURATION);
        if (duration != null) {
            Term start = terms.get(TermKey.START_DATE);
            String text = "It runs for " + months(duration.amount())
                    + (start == null ? "." : " from " + TextFacts.date(start.date()) + ".");
            points.add(new Point(text, duration.evidence(), citations(duration, start), true));
        }
        Term lock = terms.get(TermKey.LOCK_IN);
        Term notice = terms.get(TermKey.NOTICE_PERIOD);
        if (notice != null) {
            String text = "To end it, give " + notice.amount() + " days' notice"
                    + (lock == null ? "." : ", but not during the first " + months(lock.amount()) + " (the lock-in).");
            points.add(new Point(text, notice.evidence(), citations(notice, lock), true));
        } else if (lock != null) {
            points.add(new Point("The first " + months(lock.amount()) + " are a lock-in.", lock.evidence(), lock.citations(), true));
        }
        return points;
    }

    private static List<String> notes(Map<TermKey, Term> terms) {
        List<String> notes = new ArrayList<>();
        if (!terms.containsKey(TermKey.NOTICE_PERIOD)) {
            notes.add("The agreement doesn't say how much notice either side must give to end it.");
        }
        Term refund = terms.get(TermKey.DEPOSIT_REFUND);
        if (refund == null || !refund.summary().contains("within")) {
            notes.add("The agreement doesn't give a deadline for refunding the deposit.");
        }
        if (!terms.containsKey(TermKey.RENT_DUE_DAY)) {
            notes.add("The agreement doesn't say which day of the month rent is due.");
        }
        return notes;
    }

    // ---- Helpers ----

    static boolean has(String text, String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE).matcher(text).find();
    }

    private static boolean followedByRent(String sentence, Span span) {
        String after = sentence.substring(span.end(), Math.min(sentence.length(), span.end() + 12)).toLowerCase(Locale.ROOT);
        return after.contains("rent");
    }

    private static List<Integer> citations(Term a, Term b) {
        List<Integer> c = new ArrayList<>(a.citations());
        if (b != null) {
            b.citations().stream().filter(x -> !c.contains(x)).forEach(c::add);
        }
        return c;
    }

    /** Evidence is the sentence, or its first 300 characters (still a substring of the clause). */
    private static String evidence(String sentence) {
        if (sentence.length() <= 300) {
            return sentence;
        }
        int cut = sentence.lastIndexOf(' ', 300);
        return sentence.substring(0, cut > 200 ? cut : 300);
    }

    static String ordinal(int n) {
        String suffix = (n % 100 >= 11 && n % 100 <= 13) ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + suffix;
    }

    static String months(long n) {
        if (n % 12 == 0 && n >= 12) {
            return n / 12 == 1 ? "1 year" : n / 12 + " years";
        }
        return n == 1 ? "1 month" : n + " months";
    }

    static String percent(long bp) {
        return bp % 100 == 0 ? bp / 100 + "%" : String.format(Locale.ROOT, "%.2f", bp / 100.0).replaceAll("0+$", "") + "%";
    }
}
