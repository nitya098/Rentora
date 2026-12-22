package com.rentora.moveout;

/** Emails about notice to vacate. An interface so tests can capture them. */
public interface MoveOutMailer {

    void noticeGiven(String email, String name, String givenBy, String propertyNickname, String moveOutDate, String link);

    void noticeWithdrawn(String email, String name, String withdrawnBy, String propertyNickname, String link);
}
