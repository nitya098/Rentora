package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.rent.Allocation.Applied;
import com.rentora.rent.Allocation.Covered;
import com.rentora.rent.Allocation.Due;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AllocationTest {

    private final Due deposit = new Due(UUID.randomUUID(), "Security deposit", 50_000);
    private final Due feb = new Due(UUID.randomUUID(), "Rent · Feb", 20_000);
    private final Due mar = new Due(UUID.randomUUID(), "Rent · Mar", 20_000);
    private final List<Due> dues = List.of(deposit, feb, mar);

    @Test
    void paymentsCoverTheOldestChargesFirst() {
        List<Covered> covered = Allocation.cover(dues, 60_000);

        assertThat(covered).extracting(Covered::paidPaise).containsExactly(50_000L, 10_000L, 0L);
        assertThat(covered).extracting(Covered::remainingPaise).containsExactly(0L, 10_000L, 20_000L);
    }

    @Test
    void overpaymentLeavesEveryChargePaid() {
        assertThat(Allocation.cover(dues, 1_000_000)).allMatch(c -> c.remainingPaise() == 0);
        assertThat(Allocation.cover(dues, -5)).allMatch(c -> c.paidPaise() == 0);
    }

    @Test
    void aPaymentIsSplitAcrossTheChargesItFinishesAndStarts() {
        List<Applied> applied = Allocation.apply(dues, 45_000, 20_000);

        assertThat(applied).containsExactly(
                new Applied(deposit.chargeId(), "Security deposit", 5_000),
                new Applied(feb.chargeId(), "Rent · Feb", 15_000));
    }

    @Test
    void whatIsLeftAfterEveryChargeIsAnAdvance() {
        List<Applied> applied = Allocation.apply(dues, 80_000, 25_000);

        assertThat(applied).containsExactly(new Applied(mar.chargeId(), "Rent · Mar", 10_000));
        assertThat(Allocation.apply(dues, 90_000, 5_000)).isEmpty();
    }
}
