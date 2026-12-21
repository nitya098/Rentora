package com.rentora.inspection;

/**
 * IN_PROGRESS: anyone in the tenancy can record conditions and add photos. COMPLETED: the walkthrough is
 * finished and the record is read-only, waiting for review and sign-off (M4); it can be reopened until then.
 */
public enum InspectionStatus {
    IN_PROGRESS,
    COMPLETED
}
