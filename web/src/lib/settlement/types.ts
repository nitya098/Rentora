import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. Amounts are paise. */
export type SettlementStatus = Api<"SettlementStatus">;
export type ClaimKind = Api<"ClaimKind">;
export type ClaimStatus = Api<"ClaimStatus">;
export type PhotoRef = Api<"SettlementPhotoRef">;
export type ItemEvidence = Api<"SettlementItemEvidence">;
export type RepairEvidence = Api<"SettlementRepairEvidence">;
export type Claim = Api<"SettlementClaimView">;
export type Settlement = Api<"SettlementView">;
export type ClaimInput = Api<"SettlementClaimRequest">;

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
