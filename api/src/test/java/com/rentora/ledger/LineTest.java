package com.rentora.ledger;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class LineTest {

    @Test
    void aLineHasExactlyOnePositiveSide() {
        assertThatThrownBy(() -> new Line(Account.RENT_INCOME, 5, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Line(Account.RENT_INCOME, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Line.debit(Account.RENT_INCOME, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void entriesMustBalance() {
        assertThatCode(() -> Ledger.requireBalanced(List.of(
                Line.debit(Account.TENANT_RECEIVABLE, 100), Line.credit(Account.RENT_INCOME, 60),
                Line.credit(Account.DEPOSIT_LIABILITY, 40)))).doesNotThrowAnyException();
        assertThatThrownBy(() -> Ledger.requireBalanced(List.of(
                Line.debit(Account.TENANT_RECEIVABLE, 100), Line.credit(Account.RENT_INCOME, 99))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Ledger.requireBalanced(List.of(Line.debit(Account.TENANT_RECEIVABLE, 100))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
