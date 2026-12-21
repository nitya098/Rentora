package com.rentora.rent;

/**
 * Online: CREATED (order made, tenant at checkout) → CAPTURED, or FAILED. A failed order can still turn
 * CAPTURED if the gateway later reports a successful retry.
 *
 * <p>Offline: recorded by the landlord → CONFIRMED; reported by a tenant → PENDING_CONFIRMATION → CONFIRMED
 * or REJECTED by the landlord. A CONFIRMED offline payment recorded in error can be VOIDED (reversed in
 * the ledger).
 */
public enum PaymentStatus {
    CREATED,
    CAPTURED,
    FAILED,
    PENDING_CONFIRMATION,
    CONFIRMED,
    REJECTED,
    VOIDED;

    /** Counts towards what's been paid. */
    public boolean isSettled() {
        return this == CAPTURED || this == CONFIRMED;
    }
}
