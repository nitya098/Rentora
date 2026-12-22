import { describe, expect, it } from "vitest";
import { comparisonOf, type InspectionDetail, type InspectionItem, type ItemChange } from "./types";

const item = (change: ItemChange | null): InspectionItem => ({
  id: Math.random().toString(), name: "x", category: "WALLS", quantity: 1, condition: "GOOD", note: null, updatedByName: null,
  updatedAt: null, photos: [], reviews: [],
  baseline: change ? { condition: change === "NEW" ? null : "GOOD", note: null, photos: [], change } : null,
});

const detail = (type: "MOVE_IN" | "MOVE_OUT", items: InspectionItem[]) =>
  ({ summary: { type }, rooms: [{ name: "Kitchen", roomType: "KITCHEN", checkedItems: 0, items }] }) as unknown as InspectionDetail;

describe("comparisonOf", () => {
  it("counts how move-out items changed since move-in", () => {
    expect(comparisonOf(detail("MOVE_OUT", [item("WORSE"), item("WORSE"), item("SAME"), item("NEW"), item("PENDING")]))).toEqual({
      worse: 2, better: 0, same: 1, changed: 0, added: 1, pending: 1,
    });
  });

  it("is null for a move-in inspection", () => {
    expect(comparisonOf(detail("MOVE_IN", [item(null)]))).toBeNull();
  });
});
