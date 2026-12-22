package com.rentora.repair;

/** Emails about repair tickets. An interface so tests can capture them. */
public interface RepairMailer {

    /** Something happened on a ticket ({@code headline}, e.g. "Ravi marked #3 fixed"). */
    void update(String email, String name, String propertyNickname, String headline, String detail, String link);

    /** The landlord hasn't responded within the expected time. */
    void overdue(String email, String name, String propertyNickname, String ticket, String raisedAgo, String link);
}
