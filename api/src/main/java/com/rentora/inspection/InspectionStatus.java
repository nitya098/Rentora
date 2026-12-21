package com.rentora.inspection;

/**
 * IN_PROGRESS: anyone in the tenancy records conditions and photos.
 * COMPLETED: the walkthrough is finished and read-only; the other members review each item and sign.
 * LOCKED: everyone signed, or the review deadline passed. The database refuses any further change;
 * corrections can only be appended as amendments.
 */
public enum InspectionStatus {
    IN_PROGRESS,
    COMPLETED,
    LOCKED
}
