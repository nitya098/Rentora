package com.rentora.rent;

/**
 * RENT_ADJUSTMENT corrects a month already charged when the tenancy's end moves (notice given or
 * withdrawn). Its amount is signed; it's shown merged into that month's rent.
 */
public enum ChargeKind {
    DEPOSIT,
    RENT,
    RENT_ADJUSTMENT,
    /** An agreed deduction from the deposit settlement. */
    DEDUCTION
}
