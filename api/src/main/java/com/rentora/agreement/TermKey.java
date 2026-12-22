package com.rentora.agreement;

/**
 * The agreement terms Rentora extracts. Numeric terms carry a normalised {@code amount} in the unit given;
 * text-only terms carry just a plain-language summary.
 */
public enum TermKey {
    MONTHLY_RENT("Monthly rent", Unit.PAISE),
    SECURITY_DEPOSIT("Security deposit", Unit.PAISE),
    MAINTENANCE("Maintenance charges", Unit.PAISE),
    RENT_DUE_DAY("Rent due by", Unit.DAY_OF_MONTH),
    START_DATE("Start date", Unit.DATE),
    DURATION("Duration", Unit.MONTHS),
    LOCK_IN("Lock-in period", Unit.MONTHS),
    NOTICE_PERIOD("Notice period", Unit.DAYS),
    RENT_ESCALATION("Rent increase", Unit.BASIS_POINTS),
    DEPOSIT_REFUND("Deposit refund", Unit.TEXT),
    UTILITIES("Utility bills", Unit.TEXT),
    LATE_PAYMENT("Late payment", Unit.TEXT);

    public enum Unit {
        PAISE,
        DAY_OF_MONTH,
        DATE,
        MONTHS,
        DAYS,
        /** Hundredths of a percent: 5% is 500. */
        BASIS_POINTS,
        TEXT
    }

    private final String label;
    private final Unit unit;

    TermKey(String label, Unit unit) {
        this.label = label;
        this.unit = unit;
    }

    public String label() {
        return label;
    }

    public Unit unit() {
        return unit;
    }
}
