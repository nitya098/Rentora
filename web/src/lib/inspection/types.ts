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
};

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
};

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
