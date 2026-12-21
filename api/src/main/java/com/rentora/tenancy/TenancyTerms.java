package com.rentora.tenancy;

import java.time.LocalDate;

/** The money and dates both sides agree to. Amounts are in paise. */
public record TenancyTerms(
        long monthlyRentPaise,
        long securityDepositPaise,
        int rentDueDay,
        LocalDate startDate,
        LocalDate endDate,
        int noticePeriodDays) {}
