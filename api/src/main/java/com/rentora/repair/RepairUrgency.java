package com.rentora.repair;

import java.time.Duration;

/** How quickly the landlord is expected to respond (acknowledge) after a ticket is raised. */
public enum RepairUrgency {
    URGENT(Duration.ofHours(24)),
    NORMAL(Duration.ofDays(3)),
    LOW(Duration.ofDays(7));

    private final Duration responseTime;

    RepairUrgency(Duration responseTime) {
        this.responseTime = responseTime;
    }

    public Duration responseTime() {
        return responseTime;
    }
}
