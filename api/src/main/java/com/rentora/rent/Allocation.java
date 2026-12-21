package com.rentora.rent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Which charges have been paid. Payments are pooled and applied oldest charge first (FIFO): the usual
 * convention, and what tenants expect ("pay what's overdue first"). Pure, so it can be shown and tested
 * without a database.
 */
public final class Allocation {

    private Allocation() {}

    /** A charge in due-date order. */
    public record Due(UUID chargeId, String label, long amountPaise) {}

    /** How much of a charge is paid. */
    public record Covered(Due due, long paidPaise) {
        public long remainingPaise() {
            return due.amountPaise() - paidPaise;
        }
    }

    /** What part of one payment went to which charge; {@code paise} &gt; 0. */
    public record Applied(UUID chargeId, String label, long paise) {}

    /** Applies {@code totalPaid} to the charges, oldest first. */
    public static List<Covered> cover(List<Due> charges, long totalPaid) {
        List<Covered> result = new ArrayList<>(charges.size());
        long left = Math.max(0, totalPaid);
        for (Due due : charges) {
            long paid = Math.min(left, due.amountPaise());
            left -= paid;
            result.add(new Covered(due, paid));
        }
        return result;
    }

    /**
     * Where a payment of {@code amount} went, when {@code paidBefore} had already been paid by earlier
     * payments. Whatever is left after every charge is covered is an advance (amount minus the sum).
     */
    public static List<Applied> apply(List<Due> charges, long paidBefore, long amount) {
        List<Applied> applied = new ArrayList<>();
        long start = Math.max(0, paidBefore);
        long finish = start + amount;
        long cursor = 0;
        for (Due due : charges) {
            long from = Math.max(cursor, start);
            long to = Math.min(cursor + due.amountPaise(), finish);
            if (to > from) {
                applied.add(new Applied(due.chargeId(), due.label(), to - from));
            }
            cursor += due.amountPaise();
            if (cursor >= finish) {
                break;
            }
        }
        return applied;
    }
}
