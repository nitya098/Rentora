"use client";

import type { ReactNode } from "react";
import { Badge } from "@/components/ui/alert";
import { Card } from "@/components/ui/card";
import { apiUrl } from "@/lib/api";
import { cn } from "@/lib/cn";
import { formatDateTime } from "@/lib/format";
import type { InspectionDetail, InspectionItem, Photo } from "@/lib/inspection/types";
import { BaselineStrip } from "./baseline";
import { ConditionBadge } from "./item-card";

/**
 * Read-only record of every room and item: condition, note, who recorded it, photos (dispute photos
 * marked) and each reviewer's decision. `itemFooter` lets the review screen add its controls per item.
 */
export function RecordView({
  detail,
  onOpenPhoto,
  itemFooter,
  openRooms = false,
  highlightItem,
}: {
  detail: InspectionDetail;
  onOpenPhoto: (photo: Photo, item: InspectionItem) => void;
  itemFooter?: (item: InspectionItem) => ReactNode;
  openRooms?: boolean;
  highlightItem?: (item: InspectionItem) => boolean;
}) {
  return (
    <div className="space-y-4">
      {detail.rooms.map((room) => {
        const disputes = room.items.filter((i) => i.reviews.some((r) => r.decision === "DISPUTED")).length;
        return (
          <Card key={room.name} className="overflow-hidden">
            <details open={openRooms} className="group">
              <summary className="flex cursor-pointer list-none items-center justify-between gap-3 px-5 py-4 sm:px-6">
                <span className="font-display text-xl text-ink">{room.name}</span>
                <span className="flex items-center gap-2 text-sm text-ink-faint">
                  {disputes > 0 && <Badge tone="danger">{disputes} disputed</Badge>}
                  {room.items.length} items
                  <span className="inline-block transition-transform group-open:rotate-90" aria-hidden="true">
                    ›
                  </span>
                </span>
              </summary>
              <ul className="divide-y divide-line border-t border-line">
                {room.items.map((item) => (
                  <li
                    key={item.id}
                    className={cn("px-5 py-4 sm:px-6", highlightItem?.(item) && "bg-warning-soft/40")}
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0">
                        <p className="font-medium text-ink">
                          {item.name}
                          {item.quantity > 1 && <span className="font-normal text-ink-faint"> × {item.quantity}</span>}
                        </p>
                        {item.note && <p className="mt-0.5 text-sm text-ink-soft">{item.note}</p>}
                        {item.updatedByName && item.updatedAt && (
                          <p className="mt-0.5 text-xs text-ink-faint">
                            Recorded by {item.updatedByName}, {formatDateTime(item.updatedAt)}
                          </p>
                        )}
                      </div>
                      <ConditionBadge condition={item.condition} />
                    </div>
                    {item.baseline && (
                      <BaselineStrip baseline={item.baseline} onOpenPhoto={(photo) => onOpenPhoto(photo, item)} />
                    )}
                    {item.photos.length > 0 && (
                      <div className="mt-3 flex flex-wrap gap-2">
                        {item.photos.map((photo) => (
                          <Thumb key={photo.id} photo={photo} onOpen={() => onOpenPhoto(photo, item)} />
                        ))}
                      </div>
                    )}
                    {visibleReviews(item, Boolean(itemFooter)).length > 0 && (
                      <ul className="mt-3 space-y-1.5">
                        {visibleReviews(item, Boolean(itemFooter)).map((r) => (
                          <li
                            key={r.reviewerName + r.decidedAt}
                            className={cn(
                              "rounded-lg px-3 py-2 text-sm",
                              r.decision === "DISPUTED" ? "bg-danger-soft text-danger" : "bg-sage-50 text-sage-900",
                            )}
                          >
                            <span className="font-medium">
                              {r.decision === "DISPUTED" ? "Disputed" : "Accepted"} by {r.mine ? "you" : r.reviewerName}
                            </span>
                            {r.comment && <>: {r.comment}</>}
                          </li>
                        ))}
                      </ul>
                    )}
                    {itemFooter?.(item)}
                  </li>
                ))}
              </ul>
            </details>
          </Card>
        );
      })}
    </div>
  );
}

/** On the review screen the buttons already show the viewer's own "accepted", so only show their disputes. */
function visibleReviews(item: InspectionItem, reviewing: boolean) {
  return item.reviews.filter((r) => !(reviewing && r.mine && r.decision === "ACCEPTED"));
}

export function Thumb({ photo, onOpen }: { photo: Photo; onOpen: () => void }) {
  return (
    <button
      type="button"
      onClick={onOpen}
      className="relative block size-20 overflow-hidden rounded-lg border border-line bg-parchment"
      aria-label={`Open ${photo.purpose === "DISPUTE" ? "dispute " : ""}photo uploaded by ${photo.uploadedByName}`}
    >
      {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
      <img src={apiUrl(photo.url)} alt="" loading="lazy" className="size-full object-cover" />
      {photo.purpose === "DISPUTE" && (
        <span className="absolute inset-x-0 bottom-0 bg-danger/85 py-0.5 text-center text-[10px] font-medium text-white">
          Dispute
        </span>
      )}
    </button>
  );
}
