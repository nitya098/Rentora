package com.rentora.inspection;

import static com.rentora.inspection.ItemCondition.DAMAGED;
import static com.rentora.inspection.ItemCondition.GOOD;
import static com.rentora.inspection.ItemCondition.MISSING;
import static com.rentora.inspection.ItemCondition.NOT_APPLICABLE;
import static com.rentora.inspection.ItemCondition.NOT_CHECKED;
import static com.rentora.inspection.ItemCondition.NOT_WORKING;
import static com.rentora.inspection.ItemCondition.WORN;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ItemChangeTest {

    @Test
    void ranksConditionsToSpotDeterioration() {
        assertThat(ItemChange.between(GOOD, GOOD)).isEqualTo(ItemChange.SAME);
        assertThat(ItemChange.between(GOOD, WORN)).isEqualTo(ItemChange.WORSE);
        assertThat(ItemChange.between(WORN, MISSING)).isEqualTo(ItemChange.WORSE);
        assertThat(ItemChange.between(DAMAGED, GOOD)).isEqualTo(ItemChange.BETTER);
        // Damaged and not working are equally bad: a switch between them isn't deterioration.
        assertThat(ItemChange.between(DAMAGED, NOT_WORKING)).isEqualTo(ItemChange.SAME);
    }

    @Test
    void notApplicableNewAndUncheckedItemsAreNotCountedAsDamage() {
        assertThat(ItemChange.between(GOOD, NOT_APPLICABLE)).isEqualTo(ItemChange.CHANGED);
        assertThat(ItemChange.between(NOT_APPLICABLE, NOT_APPLICABLE)).isEqualTo(ItemChange.SAME);
        assertThat(ItemChange.between(null, DAMAGED)).isEqualTo(ItemChange.NEW);
        assertThat(ItemChange.between(GOOD, NOT_CHECKED)).isEqualTo(ItemChange.PENDING);
    }
}
