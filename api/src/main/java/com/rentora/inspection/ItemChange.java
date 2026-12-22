package com.rentora.inspection;

import java.util.Map;

/**
 * How an item's condition changed between move-in and move-out. Conditions are ranked GOOD &lt; WORN &lt;
 * DAMAGED = NOT_WORKING &lt; MISSING; a higher rank at move-out is WORSE. NOT_APPLICABLE has no rank: a
 * switch to or from it is CHANGED, for people to look at rather than counted as damage.
 */
public enum ItemChange {
    SAME,
    WORSE,
    BETTER,
    CHANGED,
    /** Not on the move-in record (added during the move-out walkthrough). */
    NEW,
    /** Not checked at move-out yet. */
    PENDING;

    private static final Map<ItemCondition, Integer> RANK = Map.of(
            ItemCondition.GOOD, 0,
            ItemCondition.WORN, 1,
            ItemCondition.DAMAGED, 2,
            ItemCondition.NOT_WORKING, 2,
            ItemCondition.MISSING, 3);

    public static ItemChange between(ItemCondition moveIn, ItemCondition moveOut) {
        if (moveIn == null) {
            return NEW;
        }
        if (moveOut == ItemCondition.NOT_CHECKED) {
            return PENDING;
        }
        if (moveIn == moveOut) {
            return SAME;
        }
        Integer before = RANK.get(moveIn);
        Integer after = RANK.get(moveOut);
        if (before == null || after == null) {
            return CHANGED;
        }
        return after > before ? WORSE : after < before ? BETTER : SAME;
    }
}
