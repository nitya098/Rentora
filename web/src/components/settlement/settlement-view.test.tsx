import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { resultLabel, type Claim, type Settlement } from "@/lib/settlement/types";
import { SettlementView } from "./settlement-view";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api, download: vi.fn() }) }));

const claim = (overrides: Partial<Claim> = {}): Claim => ({
  id: "c1", position: 0, kind: "DAMAGE", description: "Deep scratch on the shoe rack", originalPaise: 500_000, amountPaise: 500_000,
  status: "PENDING", responseReason: null, counterPaise: null, respondedByName: null, respondedAt: null,
  item: { itemId: "i1", name: "Shoe rack", roomName: "Entrance", before: "GOOD", after: "DAMAGED", change: "WORSE", beforeNote: null,
    afterNote: "Deep scratch", beforePhotos: [], afterPhotos: [] },
  repair: null, actions: { edit: false, respond: true, revise: false, withdraw: false }, ...overrides,
});

const settlement = (overrides: Partial<Settlement> = {}): Settlement => ({
  exists: true, isLandlord: false, blockedReason: null, status: "PROPOSED", createdAt: "2027-04-20T06:30:00Z",
  proposedAt: "2027-04-20T06:30:00Z", responseDueAt: "2027-04-27T06:30:00Z", deadlinePassed: false, agreedAt: null, agreementBasis: null,
  totals: { depositPaise: 5_400_000, depositPaidPaise: 5_400_000, owedPaise: 0, deductionsPaise: 500_000, netPaise: 4_900_000, frozen: false },
  claims: [claim()], refund: null, events: [], suggestions: [], repairs: [],
  actions: { start: false, addClaims: false, propose: false, finalizeAfterDeadline: false, recordRefund: false, confirmRefund: false, reportNotReceived: false },
  recordHash: null, ...overrides,
});

describe("SettlementView", () => {
  beforeEach(() => {
    api.mockReset();
  });

  it("summarises the result", () => {
    expect(resultLabel(4_900_000, (p) => `₹${p / 100}`)).toBe("Refund ₹49000");
    expect(resultLabel(-1_200_000, (p) => `₹${p / 100}`)).toBe("Tenants owe ₹12000");
    render(<SettlementView tenancyId="t1" settlement={settlement()} onChange={vi.fn()} />);
    expect(within(screen.getByRole("region", { name: "Settlement totals" })).getByText("Refund ₹49,000")).toBeInTheDocument();
    expect(screen.getByText("Shoe rack")).toBeInTheDocument();
  });

  it("asks the tenant why before sending a dispute, with an optional counter-offer", async () => {
    api.mockResolvedValue(settlement());
    render(<SettlementView tenancyId="t1" settlement={settlement()} onChange={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Dispute" }));
    await userEvent.click(screen.getByRole("button", { name: "Send dispute" }));
    expect(screen.getByText("Say why you dispute this deduction.")).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText(/Why you dispute it/), "Only a scuff");
    await userEvent.type(screen.getByLabelText(/What you'd accept/), "1500");
    await userEvent.click(screen.getByRole("button", { name: "Send dispute" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/settlement/claims/c1/respond", {
      method: "POST",
      json: { decision: "DISPUTE", reason: "Only a scuff", counterPaise: 150_000 },
    });
  });

  it("offers the landlord the tenants' counter-offer when lowering a disputed amount", async () => {
    const disputed = claim({
      status: "DISPUTED", responseReason: "Only a scuff", counterPaise: 150_000, respondedByName: "Asha Rao",
      actions: { edit: false, respond: false, revise: true, withdraw: true },
    });
    api.mockResolvedValue(settlement());
    render(<SettlementView tenancyId="t1" settlement={settlement({ isLandlord: true, claims: [disputed] })} onChange={vi.fn()} />);
    expect(screen.getByText(/Would accept ₹1,500/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Lower the amount" }));
    expect(screen.getByLabelText(/New amount/)).toHaveValue("1500");
    await userEvent.click(screen.getByRole("button", { name: "Lower amount" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/settlement/claims/c1/revise", {
      method: "POST",
      json: { amountPaise: 150_000, note: null },
    });
  });

  it("explains why the settlement can't start yet", () => {
    render(
      <SettlementView
        tenancyId="t1"
        settlement={settlement({ exists: false, status: null, claims: [], isLandlord: true, blockedReason: "The settlement opens once the move-out inspection is signed and locked." })}
        onChange={vi.fn()}
      />,
    );
    expect(screen.getByText(/opens once the move-out inspection/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Start the deposit settlement/ })).not.toBeInTheDocument();
  });
});
