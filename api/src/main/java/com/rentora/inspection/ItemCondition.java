package com.rentora.inspection;

public enum ItemCondition {
    NOT_CHECKED,
    GOOD,
    WORN,
    DAMAGED,
    NOT_WORKING,
    MISSING,
    NOT_APPLICABLE;

    /** Conditions that need a written note, so a later dispute has specifics to point to. */
    public boolean needsNote() {
        return this == DAMAGED || this == NOT_WORKING || this == MISSING;
    }
}
