package com.rentora.inspection;

/** NO_RESPONSE is recorded when the deadline passes without a signature. It is never treated as agreement. */
public enum SignoffOutcome {
    SIGNED,
    NO_RESPONSE
}
