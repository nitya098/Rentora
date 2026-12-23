import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type InspectionStatus = Api<"InspectionStatus">;
export type InspectionType = Api<"InspectionType">;
export type ItemCondition = Api<"ItemCondition">;
export type ItemChange = Api<"ItemChange">;
export type Photo = Api<"InspectionPhotoView">;
export type Review = Api<"InspectionReviewView">;
export type InspectionItem = Api<"InspectionItemView">;
/** Move-out only: the same item as recorded at move-in. */
export type Baseline = Api<"InspectionBaselineView">;
export type ComparisonSummary = Api<"InspectionComparisonSummary">;
export type RoomGroup = Api<"InspectionRoomGroup">;
export type InspectionSummary = Api<"InspectionSummary">;
export type ReviewState = Api<"InspectionReviewState">;
export type Signoff = Api<"InspectionSignoffView">;
export type Amendment = Api<"InspectionAmendmentView">;
export type InspectionDetail = Api<"InspectionDetail">;

export function inspectionLabel(type: InspectionSummary["type"]): string {
  return type === "MOVE_IN" ? "move-in" : "move-out";
}

export type Verification = Api<"InspectionVerificationView">;

export const CONDITIONS: Array<{ value: Exclude<ItemCondition, "NOT_CHECKED">; label: string; tone: "good" | "warn" | "bad" | "muted" }> = [
  { value: "GOOD", label: "Good", tone: "good" },
  { value: "WORN", label: "Worn", tone: "warn" },
  { value: "DAMAGED", label: "Damaged", tone: "bad" },
  { value: "NOT_WORKING", label: "Not working", tone: "bad" },
  { value: "MISSING", label: "Missing", tone: "bad" },
  { value: "NOT_APPLICABLE", label: "N/A", tone: "muted" },
];

export const CONDITION_LABEL: Record<ItemCondition, string> = {
  NOT_CHECKED: "Not checked",
  GOOD: "Good",
  WORN: "Worn",
  DAMAGED: "Damaged",
  NOT_WORKING: "Not working",
  MISSING: "Missing",
  NOT_APPLICABLE: "Not applicable",
};

/** Mirrors the server rule: these need a note before the inspection can be completed. */
export function needsNote(condition: ItemCondition): boolean {
  return condition === "DAMAGED" || condition === "NOT_WORKING" || condition === "MISSING";
}

/** Move-out only: counts of how items changed since move-in, worked out from the items themselves. */
export function comparisonOf(detail: InspectionDetail): ComparisonSummary | null {
  if (detail.summary.type !== "MOVE_OUT") return null;
  const counts: ComparisonSummary = { worse: 0, better: 0, same: 0, changed: 0, added: 0, pending: 0 };
  const key: Record<ItemChange, keyof ComparisonSummary> = {
    WORSE: "worse", BETTER: "better", SAME: "same", CHANGED: "changed", NEW: "added", PENDING: "pending",
  };
  for (const room of detail.rooms) {
    for (const item of room.items) {
      if (item.baseline) counts[key[item.baseline.change]]++;
    }
  }
  return counts;
}
