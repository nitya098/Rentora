package com.rentora.settlement;

public enum SettlementEventKind {
    STARTED,
    PROPOSED,
    CLAIM_ACCEPTED,
    CLAIM_DISPUTED,
    CLAIM_REVISED,
    CLAIM_WITHDRAWN,
    AGREED,
    REFUND_SENT,
    REFUND_CONFIRMED,
    REFUND_NOT_RECEIVED,
    SETTLED
}
