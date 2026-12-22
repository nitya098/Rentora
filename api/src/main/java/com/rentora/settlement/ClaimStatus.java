package com.rentora.settlement;

/** PENDING: waiting for the tenants. DEEMED_ACCEPTED: unanswered when the response deadline passed. */
public enum ClaimStatus {
    PENDING,
    ACCEPTED,
    DEEMED_ACCEPTED,
    DISPUTED,
    WITHDRAWN;

    /** Counts towards the deduction. */
    public boolean isAgreed() {
        return this == ACCEPTED || this == DEEMED_ACCEPTED;
    }

    /** Nothing more to decide. */
    public boolean isSettled() {
        return isAgreed() || this == WITHDRAWN;
    }
}
