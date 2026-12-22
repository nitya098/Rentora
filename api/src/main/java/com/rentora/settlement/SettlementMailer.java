package com.rentora.settlement;

/** Emails about the deposit settlement. An interface so tests can capture them. */
public interface SettlementMailer {

    void update(String email, String name, String propertyNickname, String headline, String detail, String link);
}
