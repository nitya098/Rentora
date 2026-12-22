import type { ItemCategory, RoomType } from "@/lib/tenancy/types";

export type InspectionStatus = "IN_PROGRESS" | "COMPLETED" | "LOCKED";
export type ItemCondition = "NOT_CHECKED" | "GOOD" | "WORN" | "DAMAGED" | "NOT_WORKING" | "MISSING" | "NOT_APPLICABLE";

export type Photo = {
  id: string;
  url: string;
  sha256: string;
  sizeBytes: number;
  width: number | null;
  height: number | null;
  receivedAt: string;
  uploadedByName: string;
  purpose: "RECORD" | "DISPUTE";
  canDelete: boolean;
};

export type Review = {
  reviewerName: string;
  decision: "ACCEPTED" | "DISPUTED";
  comment: string | null;
  decidedAt: string;
  mine: boolean;
};

export type InspectionItem = {
  id: string;
  name: string;
  category: ItemCategory;
  quantity: number;
  condition: ItemCondition;
  note: string | null;
  updatedByName: string | null;
  updatedAt: string | null;
  photos: Photo[];
  reviews: Review[];
  /** Move-out only: the same item as recorded at move-in. */
  baseline: Baseline | null;
};

export type ItemChange = "SAME" | "WORSE" | "BETTER" | "CHANGED" | "NEW" | "PENDING";

export type Baseline = { condition: ItemCondition | null; note: string | null; photos: Photo[]; change: ItemChange };

export type ComparisonSummary = { worse: number; better: number; same: number; changed: number; added: number; pending: number };

export type RoomGroup = { name: string; roomType: RoomType; checkedItems: number; items: InspectionItem[] };

export type InspectionSummary = {
  id: string;
  type: "MOVE_IN" | "MOVE_OUT";
  status: InspectionStatus;
  startedAt: string;
  startedByName: string;
  completedAt: string | null;
  completedByName: string | null;
  totalItems: number;
  checkedItems: number;
  photoCount: number;
  reviewDeadline: string | null;
  lockedAt: string | null;
  recordHash: string | null;
};

export type ReviewState = {
  iAmReviewer: boolean;
  iHaveSigned: boolean;
  itemsAwaitingMyReview: number;
  disputedItems: number;
  awaitingSignatureFrom: string[];
  canFinalize: boolean;
  canReopen: boolean;
};

export type Signoff = { userId: string; name: string; role: "LANDLORD" | "TENANT"; outcome: "SIGNED" | "NO_RESPONSE"; at: string };

export type Amendment = {
  id: string;
  itemId: string | null;
  itemName: string | null;
  authorName: string;
  text: string;
  createdAt: string;
};

export type InspectionDetail = {
  summary: InspectionSummary;
  editable: boolean;
  rooms: RoomGroup[];
  review: ReviewState;
  signoffs: Signoff[];
  amendments: Amendment[];
  /** Move-out only. */
  comparison: ComparisonSummary | null;
};

export function inspectionLabel(type: InspectionSummary["type"]): string {
  return type === "MOVE_IN" ? "move-in" : "move-out";
}

export type Verification = {
  storedFingerprint: string;
  recomputedFingerprint: string;
  recordMatches: boolean;
  photosChecked: number;
  photosMismatched: number;
  intact: boolean;
  checkedAt: string;
};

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
