package com.rentora.inspection;

import java.time.Instant;

/** Emails about inspections. An interface so tests can capture messages instead of sending them. */
public interface InspectionMailer {

    void reviewRequested(String email, String reviewerName, String completedBy, String propertyNickname, Instant deadline, String link,
            InspectionType type);

    void locked(String email, String name, String propertyNickname, String link, InspectionType type);
}
