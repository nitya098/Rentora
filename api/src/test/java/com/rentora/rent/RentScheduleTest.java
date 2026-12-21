package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;

import com.rentora.rent.RentSchedule.PlannedCharge;
import com.rentora.tenancy.TenancyTerms;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class RentScheduleTest {

    private static final long RENT = 18_000_00;

    @Test
    void depositOnStartThenFullMonthsOnTheDueDay() {
        TenancyTerms terms = new TenancyTerms(RENT, 54_000_00, 5, LocalDate.of(2027, 2, 1), null, 30);

        List<PlannedCharge> charges = RentSchedule.plan(terms, LocalDate.of(2027, 4, 5));

        assertThat(charges).extracting(PlannedCharge::label)
                .containsExactly("Security deposit", "Rent · Feb 2027", "Rent · Mar 2027", "Rent · Apr 2027");
        assertThat(charges.get(0).dueDate()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(charges.get(1).dueDate()).isEqualTo(LocalDate.of(2027, 2, 5));
        assertThat(charges.get(3).dueDate()).isEqualTo(LocalDate.of(2027, 4, 5));
        assertThat(charges.subList(1, 4)).allMatch(c -> c.amountPaise() == RENT && c.kind() == ChargeKind.RENT);
        assertThat(charges.get(2).period()).isEqualTo("2027-03");
    }

    @Test
    void chargesNotYetDueAreLeftOut() {
        TenancyTerms terms = new TenancyTerms(RENT, 0, 10, LocalDate.of(2027, 2, 1), null, 30);

        assertThat(RentSchedule.plan(terms, LocalDate.of(2027, 2, 9))).isEmpty();
        assertThat(RentSchedule.plan(terms, LocalDate.of(2027, 2, 10))).hasSize(1);
        assertThat(RentSchedule.plan(terms, LocalDate.of(2027, 1, 1))).isEmpty();
    }

    @Test
    void partMonthsAtTheStartAndEndAreChargedByTheDay() {
        // Starts 20 Feb (9 of 28 days), ends 10 May inclusive (10 of 31 days).
        TenancyTerms terms = new TenancyTerms(RENT, 0, 1, LocalDate.of(2027, 2, 20), LocalDate.of(2027, 5, 10), 30);

        List<PlannedCharge> charges = RentSchedule.plan(terms, LocalDate.of(2030, 1, 1));

        assertThat(charges).extracting(PlannedCharge::label)
                .containsExactly("Rent · Feb 2027 (9 days)", "Rent · Mar 2027", "Rent · Apr 2027", "Rent · May 2027 (10 days)");
        assertThat(charges.get(0).amountPaise()).isEqualTo(5_785_71); // 18,000 × 9 / 28 = 5,785.714…
        assertThat(charges.get(0).dueDate()).isEqualTo(LocalDate.of(2027, 2, 20)); // not before the start
        assertThat(charges.get(3).amountPaise()).isEqualTo(5_806_45); // 18,000 × 10 / 31 = 5,806.451…
    }

    @Test
    void theLastChargeIsDueNoLaterThanTheLastDay() {
        TenancyTerms terms = new TenancyTerms(RENT, 0, 15, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 10), 30);

        List<PlannedCharge> charges = RentSchedule.plan(terms, LocalDate.of(2030, 1, 1));

        assertThat(charges).hasSize(3);
        assertThat(charges.get(2).dueDate()).isEqualTo(LocalDate.of(2027, 3, 10));
    }

    @Test
    void roundsHalfUpToTheNearestPaisa() {
        assertThat(RentSchedule.prorate(100, 1, 3)).isEqualTo(33);
        assertThat(RentSchedule.prorate(100, 1, 8)).isEqualTo(13); // 12.5 → 13
        assertThat(RentSchedule.prorate(RENT, 31, 31)).isEqualTo(RENT);
    }
}
