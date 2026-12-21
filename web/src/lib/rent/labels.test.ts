import { describe, expect, it } from "vitest";
import { suggestedAmount, todayIso } from "./labels";

const charge = { remainingPaise: 1_800_000 } as never;

describe("suggestedAmount", () => {
  it("suggests everything due now", () => {
    expect(suggestedAmount({ totals: { dueNowPaise: 7_200_000, payablePaise: 9_000_000 } as never, nextDue: charge })).toBe(7_200_000);
  });

  it("suggests the next charge when nothing is due yet", () => {
    expect(suggestedAmount({ totals: { dueNowPaise: 0, payablePaise: 1_800_000 } as never, nextDue: charge })).toBe(1_800_000);
  });

  it("never suggests more than can be paid", () => {
    expect(suggestedAmount({ totals: { dueNowPaise: 0, payablePaise: 500_000 } as never, nextDue: charge })).toBe(500_000);
    expect(suggestedAmount({ totals: { dueNowPaise: 0, payablePaise: 0 } as never, nextDue: null })).toBe(0);
  });
});

describe("todayIso", () => {
  it("uses the local calendar date", () => {
    expect(todayIso(new Date(2027, 1, 5, 23, 59))).toBe("2027-02-05");
  });
});
