package com.rentora.rent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class IndianAmountInWordsTest {

    @Test
    void usesLakhsAndCrores() {
        assertThat(IndianAmountInWords.of(18_000_00)).isEqualTo("Rupees Eighteen Thousand Only");
        assertThat(IndianAmountInWords.of(1_20_000_00)).isEqualTo("Rupees One Lakh Twenty Thousand Only");
        assertThat(IndianAmountInWords.of(2_35_47_891_00L))
                .isEqualTo("Rupees Two Crore Thirty-Five Lakh Forty-Seven Thousand Eight Hundred Ninety-One Only");
    }

    @Test
    void includesPaise() {
        assertThat(IndianAmountInWords.of(5_785_71)).isEqualTo("Rupees Five Thousand Seven Hundred Eighty-Five and Seventy-One Paise Only");
        assertThat(IndianAmountInWords.of(101)).isEqualTo("Rupees One and One Paisa Only");
        assertThat(IndianAmountInWords.of(50)).isEqualTo("Rupees Zero and Fifty Paise Only");
    }
}
