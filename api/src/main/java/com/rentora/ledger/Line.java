package com.rentora.ledger;

/** One side of a journal entry. Exactly one of {@code debit} and {@code credit} is positive. */
public record Line(Account account, long debit, long credit) {

    public Line {
        if (debit < 0 || credit < 0 || (debit > 0) == (credit > 0)) {
            throw new IllegalArgumentException("A line has exactly one positive side");
        }
    }

    public static Line debit(Account account, long paise) {
        return new Line(account, paise, 0);
    }

    public static Line credit(Account account, long paise) {
        return new Line(account, 0, paise);
    }

    Line reversed() {
        return new Line(account, credit, debit);
    }
}
