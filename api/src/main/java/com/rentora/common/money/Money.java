package com.rentora.common.money;

/**
 * Amounts are stored and sent as whole paise; this formats them for people, e.g. 25000000 → "₹2,50,000".
 *
 * <p>Written by hand because {@code java.text.DecimalFormat} can't do Indian digit grouping (last three
 * digits, then groups of two): it would print "₹250,000".
 */
public final class Money {

    private Money() {}

    public static String format(long paise) {
        boolean negative = paise < 0;
        long abs = Math.abs(paise);
        String rupees = groupIndian(Long.toString(abs / 100));
        long fraction = abs % 100;
        String result = "₹" + rupees + (fraction == 0 ? "" : "." + (fraction < 10 ? "0" : "") + fraction);
        return negative ? "-" + result : result;
    }

    static String groupIndian(String digits) {
        if (digits.length() <= 3) {
            return digits;
        }
        String lastThree = digits.substring(digits.length() - 3);
        String rest = digits.substring(0, digits.length() - 3);
        StringBuilder grouped = new StringBuilder();
        int firstGroup = rest.length() % 2 == 0 ? 2 : 1;
        grouped.append(rest, 0, firstGroup);
        for (int i = firstGroup; i < rest.length(); i += 2) {
            grouped.append(',').append(rest, i, i + 2);
        }
        return grouped + "," + lastThree;
    }
}
