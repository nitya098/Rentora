package com.rentora.tenancy;

/**
 * DRAFT: only one side has joined. PENDING_CONFIRMATION: both sides joined, not everyone has confirmed the
 * current details. ACTIVE: everyone confirmed the same version; details are locked. CANCELLED: abandoned
 * before becoming active.
 */
public enum TenancyStatus {
    DRAFT,
    PENDING_CONFIRMATION,
    ACTIVE,
    CANCELLED;

    public boolean isEditable() {
        return this == DRAFT || this == PENDING_CONFIRMATION;
    }
}
