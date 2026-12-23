import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type RepairCategory = Api<"RepairCategory">;
export type RepairUrgency = Api<"RepairUrgency">;
export type RepairStatus = Api<"RepairStatus">;
export type RepairEventKind = Api<"RepairEventKind">;
export type CostBorneBy = Api<"CostBorneBy">;
export type RepairPhoto = Api<"RepairPhotoView">;
export type RepairEvent = Api<"RepairEventView">;
export type TicketSummary = Api<"RepairTicketSummary">;
export type TicketDetail = Api<"RepairTicketDetail">;
export type TicketList = Api<"RepairTicketList">;
export type RaiseInput = Api<"RepairRaiseRequest">;
export type ResolveInput = Api<"RepairResolveRequest">;

export const CATEGORY_LABEL: Record<RepairCategory, string> = {
  PLUMBING: "Plumbing",
  ELECTRICAL: "Electrical",
  APPLIANCE: "Appliance",
  FURNITURE: "Furniture",
  STRUCTURE: "Walls, doors & windows",
  PEST: "Pests",
  OTHER: "Other",
};

export const URGENCY: Record<RepairUrgency, { label: string; hint: string }> = {
  URGENT: { label: "Urgent", hint: "Safety or essentials: no water, power, gas leak. Response within 24 hours." },
  NORMAL: { label: "Normal", hint: "Needs fixing soon. Response within 3 days." },
  LOW: { label: "Low", hint: "Can wait. Response within a week." },
};

export const STATUS: Record<RepairStatus, { label: string; tone: "info" | "success" | "warning" | "danger" | "neutral" }> = {
  OPEN: { label: "Open", tone: "warning" },
  ACKNOWLEDGED: { label: "Acknowledged", tone: "info" },
  IN_PROGRESS: { label: "In progress", tone: "info" },
  RESOLVED: { label: "Fixed? Confirm", tone: "success" },
  CLOSED: { label: "Closed", tone: "neutral" },
  CANCELLED: { label: "Cancelled", tone: "neutral" },
};

const EVENT_TEXT: Record<RepairEventKind, string> = {
  RAISED: "reported this",
  COMMENT: "commented",
  PHOTO: "added a photo",
  ACKNOWLEDGED: "acknowledged it",
  STARTED: "started work",
  RESOLVED: "marked it fixed",
  REOPENED: "reopened it",
  CLOSED: "confirmed it's fixed",
  AUTO_CLOSED: "closed it",
  CANCELLED: "cancelled it",
};

export function eventText(kind: RepairEventKind): string {
  return EVENT_TEXT[kind];
}

/** "#3 Kitchen tap leaking" */
export function ticketLabel(t: Pick<TicketSummary, "number" | "title">): string {
  return `#${t.number} ${t.title}`;
}
