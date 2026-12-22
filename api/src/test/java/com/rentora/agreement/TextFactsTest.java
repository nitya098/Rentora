package com.rentora.agreement;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextFactsTest {

    @Test
    void indianMoneyFormats() {
        assertThat(paise("Rs. 25,000/- (Rupees Twenty Five Thousand Only)")).containsExactly(2_500_000L, 2_500_000L);
        assertThat(paise("₹1,10,000 and INR 42,000")).containsExactly(11_000_000L, 4_200_000L);
        assertThat(paise("Rs 1.2 lakh")).containsExactly(12_000_000L);
        assertThat(paise("Rs.30000 per month")).containsExactly(3_000_000L);
        assertThat(paise("Rupees One Lakh Fifty Thousand only")).containsExactly(15_000_000L);
        assertThat(paise("a sum of 45,000 rupees")).containsExactly(4_500_000L);
        assertThat(paise("flat No. 302 on the 4th floor")).isEmpty();
        assertThat(TextFacts.wordsToNumber("two lakh fifty thousand")).isEqualTo(250_000);
        assertThat(TextFacts.wordsToNumber("nineteen thousand five hundred")).isEqualTo(19_500);
    }

    @Test
    void periodsAndNotice() {
        assertThat(TextFacts.spans("eleven (11) months").getFirst().months()).isEqualTo(11);
        assertThat(TextFacts.spans("11 (eleven) months").getFirst().months()).isEqualTo(11);
        assertThat(TextFacts.spans("one month's notice").getFirst().days()).isEqualTo(30);
        assertThat(TextFacts.spans("two months' notice").getFirst().days()).isEqualTo(60);
        assertThat(TextFacts.spans("a term of two years").getFirst().months()).isEqualTo(24);
        assertThat(TextFacts.spans("90 days written notice").getFirst().days()).isEqualTo(90);
    }

    @Test
    void dueDaysPercentsAndDates() {
        assertThat(TextFacts.dueDays("on or before the 5th of every English calendar month")).containsExactly(5);
        assertThat(TextFacts.dueDays("payable within 5 days of each month")).containsExactly(5);
        assertThat(TextFacts.dueDays("made on the 20th day of January 2027")).isEmpty();
        assertThat(TextFacts.percents("increased by 7.5 percent")).containsExactly(750L);
        assertThat(dates("commencing from 1st February 2027")).containsExactly(LocalDate.of(2027, 2, 1));
        assertThat(dates("from March 1, 2027")).containsExactly(LocalDate.of(2027, 3, 1));
        assertThat(dates("w.e.f. 01.12.2027 and 1/7/2028")).containsExactly(LocalDate.of(2027, 12, 1), LocalDate.of(2028, 7, 1));
        assertThat(dates("from 1-Jan-2028")).containsExactly(LocalDate.of(2028, 1, 1));
        assertThat(dates("31/02/2027")).isEmpty();
    }

    @Test
    void formatting() {
        assertThat(TextFacts.rupees(2_50_000_00L)).isEqualTo("₹2,50,000");
        assertThat(TextFacts.rupees(1_800_050L)).isEqualTo("₹18,000.50");
        assertThat(RuleReader.percent(750)).isEqualTo("7.5%");
        assertThat(RuleReader.months(36)).isEqualTo("3 years");
    }

    private static List<Long> paise(String text) {
        return TextFacts.money(text).stream().map(TextFacts.Money::paise).toList();
    }

    private static List<LocalDate> dates(String text) {
        return TextFacts.dates(text).stream().map(TextFacts.DateAt::date).toList();
    }
}
