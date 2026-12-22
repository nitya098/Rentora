package com.rentora.ledger;

/**
 * The accounts of one tenancy's books. Balances are reported debit-positive: an asset such as
 * {@link #TENANT_RECEIVABLE} is normally positive, an income or liability account normally negative.
 */
public enum Account {
    /** What the tenants owe. Negative when they have paid in advance. */
    TENANT_RECEIVABLE,
    /** Rent earned by the landlord. */
    RENT_INCOME,
    /** The security deposit, owed back to the tenants at move-out. */
    DEPOSIT_LIABILITY,
    /** Money paid online and held by the payment gateway until it settles. */
    GATEWAY_CLEARING,
    /** Money paid straight to the landlord (cash, UPI, bank transfer), or refunded by them. */
    LANDLORD_DIRECT,
    /** Deductions the landlord keeps at settlement (damage, cleaning...). */
    DEDUCTIONS
}
