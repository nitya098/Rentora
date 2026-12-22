package com.rentora.settlement;

/**
 * DRAFT: the landlord is preparing deductions (tenants don't see them yet). PROPOSED: tenants are
 * reviewing each deduction. AGREED: every deduction accepted, withdrawn or (after the deadline) deemed
 * accepted; the result is posted to the ledger. REFUND_SENT: the landlord says the refund was paid.
 * SETTLED: the refund was confirmed (or nothing was left to pay either way); the tenancy has ended.
 */
public enum SettlementStatus {
    DRAFT,
    PROPOSED,
    AGREED,
    REFUND_SENT,
    SETTLED
}
