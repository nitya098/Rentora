import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { RentOverview } from "@/lib/rent/types";
import { RentView } from "./rent-view";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({
  useAuth: () => ({ api, download: vi.fn() }),
}));

function overview(overrides: Partial<RentOverview> = {}): RentOverview {
  return {
    active: true,
    gateway: "SIMULATED",
    totals: {
      dueNowPaise: 7_200_000,
      payablePaise: 9_000_000,
      advancePaise: 0,
      paidToDatePaise: 0,
      depositPaise: 5_400_000,
      depositHeldPaise: 0,
      monthlyRentPaise: 1_800_000,
    },
    nextDue: null,
    charges: [
      { id: "c2", kind: "RENT", label: "Rent · Feb 2027", period: "2027-02", dueDate: "2027-02-05", amountPaise: 1_800_000, paidPaise: 0, remainingPaise: 1_800_000, status: "OVERDUE" },
    ],
    payments: [
      {
        id: "p1", amountPaise: 1_800_000, method: "UPI", status: "PENDING_CONFIRMATION", payerId: "u1", payerName: "Asha Rao",
        recordedByName: "Asha Rao", paidOn: "2027-02-06", reference: "UTR 1", note: null, gatewayPaymentId: null,
        failureReason: null, decisionReason: null, createdAt: "2027-02-06T05:00:00Z", settledAt: null, receiptNumber: null,
        canConfirm: true, canVoid: false,
      },
    ],
    statement: [{ date: "2027-02-05", kind: "RENT_CHARGE", description: "Rent · Feb 2027", chargedPaise: 1_800_000, paidPaise: 0, balancePaise: 1_800_000 }],
    ledger: { balanced: true, entries: 1, totalDebitsPaise: 1_800_000, totalCreditsPaise: 1_800_000, balances: { TENANT_RECEIVABLE: 1_800_000, RENT_INCOME: -1_800_000 } },
    tenants: [{ userId: "u1", name: "Asha Rao" }],
    permissions: { canPayOnline: false, canRecordPayment: true, isLandlord: true },
    endsOn: null,
    ended: false,
    ...overrides,
  };
}

describe("RentView", () => {
  beforeEach(() => {
    api.mockReset();
  });

  it("explains that rent starts once the tenancy is active", () => {
    render(<RentView tenancyId="t1" rent={overview({ active: false })} setRent={vi.fn()} />);
    expect(screen.getByRole("heading", { name: /rent starts once the tenancy is active/i })).toBeInTheDocument();
  });

  it("shows what's due, overdue charges and that the books balance", () => {
    render(<RentView tenancyId="t1" rent={overview()} setRent={vi.fn()} />);
    const summary = screen.getByRole("region", { name: "Rent summary" });
    expect(within(summary).getByText("₹72,000")).toBeInTheDocument();
    expect(screen.getAllByText("Overdue").length).toBeGreaterThan(0);
    expect(screen.getByText(/Balanced · 1 entry/)).toBeInTheDocument();
    expect(screen.queryByRole("heading", { name: "Pay rent online" })).not.toBeInTheDocument();
  });

  it("lets the landlord confirm a reported payment", async () => {
    const setRent = vi.fn();
    const confirmed = overview();
    api.mockResolvedValue(confirmed);
    render(<RentView tenancyId="t1" rent={overview()} setRent={setRent} />);

    await userEvent.click(screen.getByRole("button", { name: "I received this" }));

    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/rent/payments/p1/confirm", { method: "POST", json: {} });
    expect(setRent).toHaveBeenCalledWith(confirmed);
  });

  it("asks for a reason before rejecting", async () => {
    render(<RentView tenancyId="t1" rent={overview()} setRent={vi.fn()} />);

    await userEvent.click(screen.getByRole("button", { name: "Reject" }));
    await userEvent.click(screen.getByRole("button", { name: "Reject payment" }));

    expect(screen.getByRole("alert")).toHaveTextContent("Add a short reason");
    expect(api).not.toHaveBeenCalled();
  });

  it("tenants pay through the simulated checkout and the result is verified by the server", async () => {
    const setRent = vi.fn();
    const paid = overview();
    api.mockImplementation(async (path?: string) => {
      if (path?.endsWith("/orders")) {
        return { paymentId: "p9", gateway: "SIMULATED", keyId: "rzp_test_simulated", orderId: "order_sim_1", amountPaise: 7_200_000, currency: "INR", description: "Rent for Flat", payerName: "Asha", payerEmail: "a@x.in" };
      }
      if (path?.startsWith("/api/v1/payments/simulator/")) {
        return { succeeded: true, gatewayOrderId: "order_sim_1", gatewayPaymentId: "pay_sim_1", signature: "sig", error: null };
      }
      return paid;
    });
    render(
      <RentView
        tenancyId="t1"
        rent={overview({ permissions: { canPayOnline: true, canRecordPayment: true, isLandlord: false } })}
        setRent={setRent}
      />,
    );

    expect(screen.getByLabelText("Amount (₹)")).toHaveValue("72000");
    await userEvent.click(screen.getByRole("button", { name: "Pay ₹72,000" }));
    const dialog = await screen.findByRole("dialog");
    await userEvent.click(within(dialog).getByRole("button", { name: "Pay ₹72,000" }));

    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/rent/payments/p9/checkout", {
      method: "POST",
      json: { gatewayOrderId: "order_sim_1", gatewayPaymentId: "pay_sim_1", signature: "sig" },
    });
    expect(setRent).toHaveBeenCalledWith(paid);
    expect(await screen.findByText(/Payment of ₹72,000 received/)).toBeInTheDocument();
  });
});
