package com.rentora.ledger;

/** Why an entry was posted. With its reference, identifies the entry (one per event). */
public enum EntryKind {
    RENT_CHARGE,
    RENT_ADJUSTMENT,
    DEPOSIT_CHARGE,
    ONLINE_PAYMENT,
    OFFLINE_PAYMENT,
    PAYMENT_VOID,
    /** An agreed settlement deduction, charged to the tenants. */
    DEDUCTION_CHARGE,
    /** At settlement, the deposit is set against everything the tenants owe. */
    DEPOSIT_APPLIED,
    /** The landlord pays back what's left. */
    DEPOSIT_REFUND,
    /** A refund the tenants say never arrived. */
    REFUND_REVERSAL
}
