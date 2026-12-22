/** Mirrors the API's rent views (RentViews.java). Amounts are paise. */

export type GatewayMode = "RAZORPAY" | "SIMULATED" | "DISABLED";
export type ChargeKind = "DEPOSIT" | "RENT";
export type ChargeStatus = "PAID" | "PARTLY_PAID" | "OVERDUE" | "DUE_TODAY" | "UPCOMING";
export type PaymentMethod = "ONLINE" | "UPI" | "BANK_TRANSFER" | "CASH" | "CHEQUE" | "OTHER";
export type PaymentStatus =
  | "CREATED"
  | "CAPTURED"
  | "FAILED"
  | "PENDING_CONFIRMATION"
  | "CONFIRMED"
  | "REJECTED"
  | "VOIDED";
export type EntryKind = "RENT_CHARGE" | "DEPOSIT_CHARGE" | "ONLINE_PAYMENT" | "OFFLINE_PAYMENT" | "PAYMENT_VOID";
export type Account = "TENANT_RECEIVABLE" | "RENT_INCOME" | "DEPOSIT_LIABILITY" | "GATEWAY_CLEARING" | "LANDLORD_DIRECT";

export type Charge = {
  id: string;
  kind: ChargeKind;
  label: string;
  period: string | null;
  dueDate: string;
  amountPaise: number;
  paidPaise: number;
  remainingPaise: number;
  status: ChargeStatus;
};

export type Payment = {
  id: string;
  amountPaise: number;
  method: PaymentMethod;
  status: PaymentStatus;
  payerId: string;
  payerName: string;
  recordedByName: string;
  paidOn: string | null;
  reference: string | null;
  note: string | null;
  gatewayPaymentId: string | null;
  failureReason: string | null;
  decisionReason: string | null;
  createdAt: string;
  settledAt: string | null;
  receiptNumber: string | null;
  canConfirm: boolean;
  canVoid: boolean;
};

export type StatementRow = {
  date: string;
  kind: EntryKind;
  description: string;
  chargedPaise: number;
  paidPaise: number;
  balancePaise: number;
};

export type RentOverview = {
  active: boolean;
  gateway: GatewayMode;
  totals: {
    dueNowPaise: number;
    payablePaise: number;
    advancePaise: number;
    paidToDatePaise: number;
    depositPaise: number;
    depositHeldPaise: number;
    monthlyRentPaise: number;
  };
  nextDue: Charge | null;
  charges: Charge[];
  payments: Payment[];
  statement: StatementRow[];
  ledger: {
    balanced: boolean;
    entries: number;
    totalDebitsPaise: number;
    totalCreditsPaise: number;
    balances: Partial<Record<Account, number>>;
  };
  tenants: { userId: string; name: string }[];
  permissions: { canPayOnline: boolean; canRecordPayment: boolean; isLandlord: boolean };
  /** Last day of the tenancy (agreed end date or notice), if known. Rent stops after it. */
  endsOn: string | null;
  /** The deposit is settled and the tenancy is over: everything is read-only. */
  ended: boolean;
};

export type CheckoutView = {
  paymentId: string;
  gateway: GatewayMode;
  keyId: string | null;
  orderId: string;
  amountPaise: number;
  currency: string;
  description: string;
  payerName: string;
  payerEmail: string;
};

export type CheckoutResult = { gatewayOrderId: string; gatewayPaymentId: string; signature: string };
