package com.rentora.rent;

/**
 * Writes amounts the way Indian receipts do: "Rupees One Lakh Twenty Thousand and Fifty Paise Only".
 * Uses the Indian system (thousand, lakh, crore) rather than million and billion.
 */
public final class IndianAmountInWords {

    private static final String[] ONES = {"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
    private static final String[] TENS = {"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};

    private IndianAmountInWords() {}

    public static String of(long paise) {
        if (paise < 0) {
            throw new IllegalArgumentException("Negative amount");
        }
        long rupees = paise / 100;
        int fraction = (int) (paise % 100);
        StringBuilder words = new StringBuilder("Rupees ").append(rupees == 0 ? "Zero" : words(rupees));
        if (fraction > 0) {
            words.append(" and ").append(belowHundred(fraction)).append(fraction == 1 ? " Paisa" : " Paise");
        }
        return words.append(" Only").toString();
    }

    static String words(long n) {
        StringBuilder out = new StringBuilder();
        long crores = n / 10_000_000;
        n %= 10_000_000;
        if (crores > 0) {
            out.append(words(crores)).append(" Crore ");
        }
        append(out, n / 100_000, "Lakh");
        n %= 100_000;
        append(out, n / 1_000, "Thousand");
        n %= 1_000;
        append(out, n / 100, "Hundred");
        n %= 100;
        if (n > 0) {
            out.append(belowHundred((int) n));
        }
        return out.toString().strip();
    }

    private static void append(StringBuilder out, long count, String unit) {
        if (count > 0) {
            out.append(belowHundred((int) count)).append(' ').append(unit).append(' ');
        }
    }

    private static String belowHundred(int n) {
        if (n < 20) {
            return ONES[n];
        }
        return TENS[n / 10] + (n % 10 == 0 ? "" : "-" + ONES[n % 10]);
    }
}
