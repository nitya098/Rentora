package com.rentora.rent;

import java.util.List;

/** Emails about rent. An interface so tests can capture messages instead of sending them. */
public interface RentMailer {

    void receiptIssued(String email, String name, String propertyNickname, String amount, String receiptNumber, String link);

    void paymentReported(String landlordEmail, String landlordName, String tenantName, String propertyNickname,
            String amount, String link);

    /** {@code lines} like "Rent · Mar 2027: ₹18,000 due 1 Mar 2027". */
    void reminder(String email, String name, String propertyNickname, List<String> lines, boolean overdue, String link);

    void overdueNotice(String landlordEmail, String landlordName, String propertyNickname, List<String> lines, String link);
}
