package com.rentora.auth.otp;

import java.time.Duration;

/** Delivers a login code. An interface so tests can capture codes instead of sending email. */
public interface LoginCodeMailer {

    void sendLoginCode(String email, String code, Duration validFor);
}
