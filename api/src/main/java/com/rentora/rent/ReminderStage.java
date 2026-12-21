package com.rentora.rent;

/** When rent reminders go out, in days relative to the due date. */
public enum ReminderStage {
    UPCOMING(-3),
    DUE(0),
    OVERDUE(3),
    FINAL_NOTICE(10);

    private final int offsetDays;

    ReminderStage(int offsetDays) {
        this.offsetDays = offsetDays;
    }

    public int offsetDays() {
        return offsetDays;
    }

    public boolean overdue() {
        return offsetDays > 0;
    }
}
