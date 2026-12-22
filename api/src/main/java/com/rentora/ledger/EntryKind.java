package com.rentora.ledger;

/** Why an entry was posted. With its reference, identifies the entry (one per event). */
public enum EntryKind {
    RENT_CHARGE,
    RENT_ADJUSTMENT,
    DEPOSIT_CHARGE,
    ONLINE_PAYMENT,
    OFFLINE_PAYMENT,
    PAYMENT_VOID
}
