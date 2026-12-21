package com.rentora.common.money;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void formatsWholeRupeesWithIndianGrouping() {
        assertThat(Money.format(2_500_000)).isEqualTo("₹25,000");
        assertThat(Money.format(25_000_000)).isEqualTo("₹2,50,000");
    }

    @Test
    void keepsPaiseWhenPresent() {
        assertThat(Money.format(123_456)).isEqualTo("₹1,234.56");
    }
}
