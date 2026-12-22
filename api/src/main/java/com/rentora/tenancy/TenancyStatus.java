package com.rentora.tenancy;

/**
 * DRAFT: only one side has joined. PENDING_CONFIRMATION: both sides joined, not everyone has confirmed the
 * current details. ACTIVE: everyone confirmed the same version; details are locked. CANCELLED: abandoned
 * before becoming active. ENDED: the deposit has been settled; the record is kept read-only.
 */
public enum TenancyStatus {
    DRAFT,
    PENDING_CONFIRMATION,
    ACTIVE,
    CANCELLED,
    ENDED;

    public boolean isEditable() {
        return this == DRAFT || this == PENDING_CONFIRMATION;
    }
}
