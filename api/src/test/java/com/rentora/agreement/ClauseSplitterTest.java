package com.rentora.agreement;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClauseSplitterTest {

    @Test
    void numberedClausesAcrossPagesWithWrappedLines() {
        List<Clause> clauses = ClauseSplitter.split(List.of(
                "RENT AGREEMENT\n\nThis agreement is made between the Owner and the Tenant for the flat described below.\n"
                        + "1. Rent is Rs. 20,000 per\nmonth.\n2. The deposit is refund-\nable on vacating.\n",
                "3. Notice: one month.\n\nSigned by both parties on the day written above, in the presence of witnesses."));
        assertThat(clauses).extracting(Clause::label)
                .containsExactly("Paragraph 1", "Clause 1", "Clause 2", "Clause 3", "Paragraph 5");
        assertThat(clauses.get(0).text()).startsWith("RENT AGREEMENT This agreement");
        assertThat(clauses.get(1).text()).isEqualTo("1. Rent is Rs. 20,000 per month.");
        assertThat(clauses.get(2).text()).contains("refundable");
        assertThat(clauses.get(3).page()).isEqualTo(2);
        assertThat(clauses).extracting(Clause::ordinal).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void longPassagesAreSplitAtSentences() {
        String sentence = "The Tenant shall keep the premises in good and tenantable condition at all times. ";
        List<Clause> clauses = ClauseSplitter.split(List.of(sentence.repeat(40)));
        assertThat(clauses).hasSizeGreaterThan(1).allMatch(c -> c.text().length() <= ClauseSplitter.MAX_CHARS);
        assertThat(clauses.getFirst().text()).endsWith("times.");
    }

    @Test
    void redactsIdentityAndContactDetailsOnly() {
        String text = "Aadhaar 4521 8834 1290, PAN ABCPK1234D, phone +91 98450 12345 or 9741234567, mail a.b@example.co.in. "
                + "Rent Rs. 25,000 from 01/02/2027, deposit Rs. 2,50,000.";
        assertThat(Redactor.redact(text)).isEqualTo("Aadhaar [ID NUMBER], PAN [PAN], phone [PHONE] or [PHONE], mail [EMAIL]. "
                + "Rent Rs. 25,000 from 01/02/2027, deposit Rs. 2,50,000.");
    }

    @Test
    void searchFindsClausesBySynonym() {
        List<Clause> clauses = ClauseSplitter.split(List.of("""
                1. The Licensee shall pay a license fee of Rs. 30,000 per month.

                2. The advance amount of Rs. 1,00,000 shall be returned when the Licensee vacates.

                3. No pets are allowed in the flat without written consent.
                """));
        assertThat(ClauseSearch.top(clauses, "When do I get my deposit back?", 1)).extracting(Clause::ordinal).containsExactly(2);
        assertThat(ClauseSearch.top(clauses, "Can I keep a dog?", 1)).extracting(Clause::ordinal).containsExactly(3);
        assertThat(ClauseSearch.top(clauses, "xyzzy", 3)).isEmpty();
    }
}
