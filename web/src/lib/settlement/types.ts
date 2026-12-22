import type { ItemChange, ItemCondition } from "@/lib/inspection/types";
import type { PaymentMethod } from "@/lib/rent/types";
import type { CostBorneBy, RepairStatus } from "@/lib/repair/types";

/** Mirrors SettlementViews.java. Amounts are paise. */
export type SettlementStatus = "DRAFT" | "PROPOSED" | "AGREED" | "REFUND_SENT" | "SETTLED";
export type ClaimKind = "DAMAGE" | "MISSING_ITEM" | "CLEANING" | "REPAIR" | "UTILITIES" | "OTHER";
export type ClaimStatus = "PENDING" | "ACCEPTED" | "DEEMED_ACCEPTED" | "DISPUTED" | "WITHDRAWN";

export type PhotoRef = { id: string; url: string };

export type ItemEvidence = {
  itemId: string;
  name: string;
  roomName: string;
  before: ItemCondition | null;
  after: ItemCondition;
  change: ItemChange;
  beforeNote: string | null;
  afterNote: string | null;
  beforePhotos: PhotoRef[];
  afterPhotos: PhotoRef[];
};

export type RepairEvidence = {
  ticketId: string;
  number: number;
  title: string;
  status: RepairStatus;
  costPaise: number | null;
  costBorneBy: CostBorneBy | null;
};

export type Claim = {
  id: string;
  position: number;
  kind: ClaimKind;
  description: string;
  originalPaise: number;
  amountPaise: number;
  status: ClaimStatus;
  responseReason: string | null;
  counterPaise: number | null;
  respondedByName: string | null;
  respondedAt: string | null;
  item: ItemEvidence | null;
  repair: RepairEvidence | null;
  actions: { edit: boolean; respond: boolean; revise: boolean; withdraw: boolean };
};

export type Settlement = {
  exists: boolean;
  isLandlord: boolean;
  blockedReason: string | null;
  status: SettlementStatus | null;
  createdAt: string | null;
  proposedAt: string | null;
  responseDueAt: string | null;
  deadlinePassed: boolean;
  agreedAt: string | null;
  agreementBasis: "ALL_ACCEPTED" | "DEADLINE_PASSED" | null;
  totals: {
    depositPaise: number;
    depositPaidPaise: number;
    owedPaise: number;
    deductionsPaise: number;
    netPaise: number;
    frozen: boolean;
  };
  claims: Claim[];
  refund: {
    id: string;
    amountPaise: number;
    method: PaymentMethod;
    paidOn: string;
    reference: string | null;
    recordedAt: string;
    status: "SENT" | "CONFIRMED" | "NOT_RECEIVED";
    decisionReason: string | null;
  } | null;
  events: { kind: string; actorName: string; message: string | null; createdAt: string }[];
  suggestions: { itemId: string; name: string; roomName: string; before: ItemCondition | null; after: ItemCondition }[];
  repairs: { ticketId: string; number: number; title: string; costPaise: number | null; costBorneBy: CostBorneBy | null }[];
  actions: {
    start: boolean;
    addClaims: boolean;
    propose: boolean;
    finalizeAfterDeadline: boolean;
    recordRefund: boolean;
    confirmRefund: boolean;
    reportNotReceived: boolean;
  };
  recordHash: string | null;
};

export const KIND_LABEL: Record<ClaimKind, string> = {
  DAMAGE: "Damage",
  MISSING_ITEM: "Missing item",
  CLEANING: "Cleaning",
  REPAIR: "Repair",
  UTILITIES: "Utility bills",
  OTHER: "Other",
};

export const CLAIM_STATUS: Record<ClaimStatus, { label: string; tone: "info" | "success" | "warning" | "danger" | "neutral" }> = {
  PENDING: { label: "Awaiting tenants", tone: "warning" },
  ACCEPTED: { label: "Accepted", tone: "success" },
  DEEMED_ACCEPTED: { label: "Accepted (no reply)", tone: "success" },
  DISPUTED: { label: "Disputed", tone: "danger" },
  WITHDRAWN: { label: "Withdrawn", tone: "neutral" },
};

export const STATUS_LABEL: Record<SettlementStatus, string> = {
  DRAFT: "Draft",
  PROPOSED: "Awaiting the tenants",
  AGREED: "Agreed",
  REFUND_SENT: "Refund sent",
  SETTLED: "Settled",
};

/** "Refund ₹49,000" or "Tenants owe ₹12,000", from the net amount. */
export function resultLabel(netPaise: number, format: (paise: number) => string): string {
  if (netPaise > 0) return `Refund ${format(netPaise)}`;
  if (netPaise < 0) return `Tenants owe ${format(-netPaise)}`;
  return "Nothing to pay either way";
}
