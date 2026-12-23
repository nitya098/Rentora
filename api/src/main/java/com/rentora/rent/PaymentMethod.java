package com.rentora.rent;

import java.util.Locale;

public enum PaymentMethod {
    ONLINE("Online"),
    UPI("UPI"),
    BANK_TRANSFER("Bank transfer"),
    CASH("Cash"),
    CHEQUE("Cheque"),
    OTHER("Other");

    private final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** For use mid-sentence: "by UPI", "by bank transfer". */
    public String inSentence() {
        return this == UPI ? label : label.toLowerCase(Locale.ROOT);
    }
}
