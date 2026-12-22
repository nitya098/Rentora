package com.rentora.agreement;

import com.rentora.agreement.Analysis.Term;

/** Human-readable term values: "₹25,000", "30 days", "11 months", "5th of the month", "5%", "1 February 2027". */
public final class TermFormat {

    private TermFormat() {}

    public static String value(Term t) {
        return switch (t.key().unit()) {
            case PAISE -> t.amount() == null ? null : TextFacts.rupees(t.amount());
            case DAYS -> t.amount() == null ? null : t.amount() + (t.amount() == 1 ? " day" : " days");
            case MONTHS -> t.amount() == null ? null : RuleReader.months(t.amount());
            case DAY_OF_MONTH -> t.amount() == null ? null : RuleReader.ordinal(t.amount().intValue()) + " of the month";
            case BASIS_POINTS -> t.amount() == null ? null : RuleReader.percent(t.amount());
            case DATE -> t.date() == null ? null : TextFacts.date(t.date());
            case TEXT -> null;
        };
    }
}
