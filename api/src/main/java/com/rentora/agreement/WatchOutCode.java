package com.rentora.agreement;

/** Kinds of clause worth a second look. The evaluation set scores engines on these codes. */
public enum WatchOutCode {
    NON_REFUNDABLE_DEPOSIT("Part of the deposit may not come back"),
    LOCK_IN_PENALTY("Leaving early costs money"),
    MOVE_OUT_CHARGES("Fixed charges at move-out"),
    ENTRY_WITHOUT_NOTICE("The landlord can enter without notice"),
    ONE_SIDED_TERMINATION("Only one side can end it easily"),
    HIGH_ESCALATION("Steep rent increase"),
    LATE_FEE("Late payment charges"),
    HIGH_DEPOSIT("Deposit is many months of rent"),
    OTHER("Worth a closer look");

    private final String title;

    WatchOutCode(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
