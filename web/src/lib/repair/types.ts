/** Mirrors RepairViews.java. */
export type RepairCategory = "PLUMBING" | "ELECTRICAL" | "APPLIANCE" | "FURNITURE" | "STRUCTURE" | "PEST" | "OTHER";
export type RepairUrgency = "URGENT" | "NORMAL" | "LOW";
export type RepairStatus = "OPEN" | "ACKNOWLEDGED" | "IN_PROGRESS" | "RESOLVED" | "CLOSED" | "CANCELLED";
export type RepairEventKind =
  | "RAISED"
  | "COMMENT"
  | "PHOTO"
  | "ACKNOWLEDGED"
  | "STARTED"
  | "RESOLVED"
  | "REOPENED"
  | "CLOSED"
  | "AUTO_CLOSED"
  | "CANCELLED";
export type CostBorneBy = "LANDLORD" | "TENANT" | "SHARED";

export type RepairPhoto = { id: string; url: string; sha256: string; receivedAt: string; uploadedByName: string };

export type RepairEvent = {
  id: string;
  kind: RepairEventKind;
  actorName: string;
  message: string | null;
  createdAt: string;
  photos: RepairPhoto[];
};

export type TicketSummary = {
  id: string;
  number: number;
  title: string;
  category: RepairCategory;
  urgency: RepairUrgency;
  roomName: string | null;
  status: RepairStatus;
  raisedByName: string;
  raisedAt: string;
  responseDueAt: string;
  overdue: boolean;
  updatedAt: string;
  photos: number;
  comments: number;
};

export type TicketDetail = {
  summary: TicketSummary;
  description: string;
  costPaise: number | null;
  costBorneBy: CostBorneBy | null;
  acknowledgedAt: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  events: RepairEvent[];
  actions: {
    acknowledge: boolean;
    start: boolean;
    resolve: boolean;
    close: boolean;
    reopen: boolean;
    cancel: boolean;
    comment: boolean;
  };
};

export type TicketList = {
  open: number;
  overdue: number;
  awaitingConfirmation: number;
  tickets: TicketSummary[];
  canRaise: boolean;
  rooms: string[];
};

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
