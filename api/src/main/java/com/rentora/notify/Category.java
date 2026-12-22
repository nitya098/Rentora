package com.rentora.notify;

/** What a notification is about; email for each can be turned off, except {@link #ACCOUNT}. */
public enum Category {
    ACCOUNT("Account", false),
    RENT("Rent and payments", true),
    INSPECTION("Inspections", true),
    REPAIRS("Repairs", true),
    MOVE_OUT("Notice and move-out", true),
    SETTLEMENT("Deposit settlement", true);

    private final String label;
    private final boolean optional;

    Category(String label, boolean optional) {
        this.label = label;
        this.optional = optional;
    }

    public String label() {
        return label;
    }

    /** Whether people may turn off email for it. */
    public boolean optional() {
        return optional;
    }
}
