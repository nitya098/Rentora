import type { Account, ChargeStatus, PaymentMethod, PaymentStatus, RentOverview } from "./types";

type Tone = "info" | "success" | "warning" | "danger" | "neutral";

export const CHARGE_STATUS: Record<ChargeStatus, { label: string; tone: Tone }> = {
  PAID: { label: "Paid", tone: "success" },
  PARTLY_PAID: { label: "Partly paid", tone: "info" },
  OVERDUE: { label: "Overdue", tone: "danger" },
  DUE_TODAY: { label: "Due today", tone: "warning" },
  UPCOMING: { label: "Upcoming", tone: "neutral" },
};

export const PAYMENT_STATUS: Record<PaymentStatus, { label: string; tone: Tone }> = {
  CREATED: { label: "Not completed", tone: "neutral" },
  CAPTURED: { label: "Paid", tone: "success" },
  CONFIRMED: { label: "Confirmed", tone: "success" },
  PENDING_CONFIRMATION: { label: "Awaiting landlord", tone: "warning" },
  FAILED: { label: "Failed", tone: "danger" },
  REJECTED: { label: "Rejected", tone: "danger" },
  VOIDED: { label: "Voided", tone: "neutral" },
};

export const METHOD_LABEL: Record<PaymentMethod, string> = {
  ONLINE: "Online",
  UPI: "UPI",
  BANK_TRANSFER: "Bank transfer",
  CASH: "Cash",
  CHEQUE: "Cheque",
  OTHER: "Other",
};

/** Methods someone can record by hand (online payments record themselves). */
export const OFFLINE_METHODS: PaymentMethod[] = ["UPI", "BANK_TRANSFER", "CASH", "CHEQUE", "OTHER"];

export const ACCOUNT_LABEL: Record<Account, string> = {
  TENANT_RECEIVABLE: "Owed by tenants",
  RENT_INCOME: "Rent income",
  DEPOSIT_LIABILITY: "Deposit owed back",
  GATEWAY_CLEARING: "Paid online (gateway)",
  LANDLORD_DIRECT: "Paid to landlord directly",
  DEDUCTIONS: "Kept from the deposit",
};

/**
 * What the Pay button suggests: everything due now, or else the next charge. Never more than the API
 * will accept (payable), never less than ₹1.
 */
export function suggestedAmount(rent: Pick<RentOverview, "totals" | "nextDue">): number {
  const { dueNowPaise, payablePaise } = rent.totals;
  const wanted = dueNowPaise > 0 ? dueNowPaise : (rent.nextDue?.remainingPaise ?? 0);
  return Math.min(Math.max(wanted, 0), payablePaise);
}

/** Today's date in the browser's time zone, as YYYY-MM-DD (for date inputs). */
export function todayIso(now: Date = new Date()): string {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}
