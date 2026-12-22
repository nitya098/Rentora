package com.rentora.agreement;

import java.util.regex.Pattern;

/**
 * Removes identity numbers and contact details before agreement text leaves Rentora for an AI provider.
 * Rent, dates and clause wording are untouched; only Aadhaar and PAN numbers, phone numbers and email
 * addresses are replaced.
 */
public final class Redactor {

    private static final Pattern AADHAAR = Pattern.compile("\\b[2-9]\\d{3}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b");
    private static final Pattern PAN = Pattern.compile("\\b[A-Z]{5}\\d{4}[A-Z]\\b");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(?<!\\d,)(?:\\+91[\\s-]?|0)?[6-9]\\d{4}[\\s-]?\\d{5}(?!\\d)(?!,\\d)");

    private Redactor() {}

    public static String redact(String text) {
        String out = AADHAAR.matcher(text).replaceAll("[ID NUMBER]");
        out = PAN.matcher(out).replaceAll("[PAN]");
        out = EMAIL.matcher(out).replaceAll("[EMAIL]");
        return PHONE.matcher(out).replaceAll("[PHONE]");
    }
}
