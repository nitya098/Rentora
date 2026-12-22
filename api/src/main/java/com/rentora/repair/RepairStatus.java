package com.rentora.repair;

/**
 * OPEN → ACKNOWLEDGED → IN_PROGRESS → RESOLVED (landlord says it's fixed) → CLOSED (a tenant confirms, or
 * automatically after a week). A tenant can reopen a resolved ticket with a reason. The person who raised a
 * ticket can cancel it until work starts.
 */
public enum RepairStatus {
    OPEN,
    ACKNOWLEDGED,
    IN_PROGRESS,
    RESOLVED,
    CLOSED,
    CANCELLED;

    public boolean isFinished() {
        return this == CLOSED || this == CANCELLED;
    }

    /** Waiting on the landlord. */
    public boolean isWithLandlord() {
        return this == OPEN || this == ACKNOWLEDGED || this == IN_PROGRESS;
    }
}
