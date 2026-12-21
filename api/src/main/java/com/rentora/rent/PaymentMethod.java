package com.rentora.rent;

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
}
