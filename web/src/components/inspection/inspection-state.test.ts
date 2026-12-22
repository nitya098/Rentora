import { describe, expect, it } from "vitest";
import type { InspectionDetail, InspectionItem } from "@/lib/inspection/types";
import { addPhoto, removePhoto, replaceItem } from "./inspection-state";

const item = (id: string, condition: InspectionItem["condition"] = "NOT_CHECKED"): InspectionItem => ({
  id, name: id, category: "WALLS", quantity: 1, condition, note: null, updatedByName: null, updatedAt: null, photos: [], reviews: [], baseline: null,
});

const detail: InspectionDetail = {
  editable: true,
  summary: {
    id: "i", type: "MOVE_IN", status: "IN_PROGRESS", startedAt: "", startedByName: "Asha", completedAt: null,
    completedByName: null, totalItems: 3, checkedItems: 0, photoCount: 0, reviewDeadline: null, lockedAt: null, recordHash: null,
  },
  review: { iAmReviewer: false, iHaveSigned: false, itemsAwaitingMyReview: 0, disputedItems: 0, awaitingSignatureFrom: [], canFinalize: false, canReopen: false },
  signoffs: [],
  amendments: [],
  comparison: null,
  rooms: [
    { name: "Kitchen", roomType: "KITCHEN", checkedItems: 0, items: [item("a"), item("b")] },
    { name: "Bedroom", roomType: "BEDROOM", checkedItems: 0, items: [item("c")] },
  ],
};

const photo = { id: "p1", url: "/x", sha256: "f".repeat(64), sizeBytes: 1, width: 1, height: 1, receivedAt: "", uploadedByName: "Asha", purpose: "RECORD" as const, canDelete: true };

describe("inspection state", () => {
  it("recounts checked items per room and overall", () => {
    const next = replaceItem(detail, item("b", "GOOD"));
    expect(next.rooms[0].checkedItems).toBe(1);
    expect(next.summary.checkedItems).toBe(1);
    expect(next.summary.totalItems).toBe(3);
  });

  it("tracks photo counts", () => {
    const withPhoto = addPhoto(detail, "c", photo);
    expect(withPhoto.summary.photoCount).toBe(1);
    expect(withPhoto.rooms[1].items[0].photos).toHaveLength(1);
    expect(removePhoto(withPhoto, "c", "p1").summary.photoCount).toBe(0);
  });
});
