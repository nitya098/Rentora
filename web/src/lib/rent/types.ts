import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. Amounts are paise. */
export type GatewayMode = Api<"GatewayMode">;
export type ChargeKind = Api<"ChargeKind">;
export type ChargeStatus = Api<"RentChargeStatus">;
export type PaymentMethod = Api<"PaymentMethod">;
export type PaymentStatus = Api<"PaymentStatus">;
export type EntryKind = Api<"EntryKind">;
export type Charge = Api<"RentChargeView">;
export type Payment = Api<"RentPaymentView">;
export type StatementRow = Api<"RentStatementRowView">;
/** `endsOn`: last day of the tenancy, if known (rent stops after it); `ended`: settled and read-only. */
export type RentOverview = Api<"RentOverview">;
export type CheckoutView = Api<"RentCheckoutView">;
export type CheckoutResult = Api<"RentCheckoutResult">;
export type SimulatedCheckout = Api<"RentSimulatedCheckout">;
export type OfflinePaymentInput = Api<"RentOfflinePaymentRequest">;
export type Account = keyof RentOverview["ledger"]["balances"];
