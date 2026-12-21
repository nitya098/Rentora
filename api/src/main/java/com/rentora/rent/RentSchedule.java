package com.rentora.rent;

import com.rentora.tenancy.TenancyTerms;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Works out what tenants owe from the agreed terms. Pure: the same terms and date always give the same
 * charges, so generation can run any number of times.
 *
 * <ul>
 *   <li>The security deposit is due on the start date.
 *   <li>Rent is charged per calendar month, due on the agreed day (or the start date in the first month,
 *       if that is later; or the last day in the final month, if that is earlier).
 *   <li>A part month at the start or end is charged by the day: rent × days ÷ days in that month, rounded
 *       to the nearest paisa. The end date is the last day of the tenancy (inclusive).
 * </ul>
 */
public final class RentSchedule {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private RentSchedule() {}

    public record PlannedCharge(ChargeKind kind, String period, LocalDate dueDate, long amountPaise, String label) {}

    /** Every charge due on or before {@code through}, in due-date order. */
    public static List<PlannedCharge> plan(TenancyTerms terms, LocalDate through) {
        List<PlannedCharge> charges = new ArrayList<>();
        LocalDate start = terms.startDate();
        LocalDate end = terms.endDate();
        if (terms.securityDepositPaise() > 0 && !start.isAfter(through)) {
            charges.add(new PlannedCharge(ChargeKind.DEPOSIT, null, start, terms.securityDepositPaise(), "Security deposit"));
        }
        for (YearMonth month = YearMonth.from(start); end == null || !month.isAfter(YearMonth.from(end)); month = month.plusMonths(1)) {
            LocalDate from = max(month.atDay(1), start);
            LocalDate to = end == null ? month.atEndOfMonth() : min(month.atEndOfMonth(), end);
            LocalDate due = min(max(month.atDay(terms.rentDueDay()), start), to);
            if (due.isAfter(through)) {
                break;
            }
            int days = to.getDayOfMonth() - from.getDayOfMonth() + 1;
            boolean fullMonth = days == month.lengthOfMonth();
            long amount = fullMonth ? terms.monthlyRentPaise() : prorate(terms.monthlyRentPaise(), days, month.lengthOfMonth());
            String label = "Rent · " + MONTH.format(month) + (fullMonth ? "" : " (" + days + (days == 1 ? " day)" : " days)"));
            if (amount > 0) {
                charges.add(new PlannedCharge(ChargeKind.RENT, month.toString(), due, amount, label));
            }
        }
        return charges;
    }

    static long prorate(long monthlyPaise, int days, int daysInMonth) {
        return BigDecimal.valueOf(monthlyPaise)
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(daysInMonth), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }
}
