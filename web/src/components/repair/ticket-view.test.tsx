import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { TicketDetail } from "@/lib/repair/types";
import { TicketView } from "./ticket-view";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api }) }));

function ticket(actions: Partial<TicketDetail["actions"]> = {}, overrides: Partial<TicketDetail> = {}): TicketDetail {
  return {
    summary: {
      id: "r1", number: 3, title: "Kitchen tap leaking", category: "PLUMBING", urgency: "URGENT", roomName: "Kitchen",
      status: "OPEN", raisedByName: "Asha Rao", raisedAt: "2027-03-01T05:00:00Z", responseDueAt: "2027-03-02T05:00:00Z",
      overdue: true, updatedAt: "2027-03-01T05:00:00Z", photos: 0, comments: 0,
    },
    description: "Drips all night",
    costPaise: null, costBorneBy: null, acknowledgedAt: null, resolvedAt: null, closedAt: null,
    events: [{ id: "e1", kind: "RAISED", actorName: "Asha Rao", message: null, createdAt: "2027-03-01T05:00:00Z", photos: [] }],
    actions: { acknowledge: false, start: false, resolve: false, close: false, reopen: false, cancel: false, comment: true, ...actions },
    ...overrides,
  };
}

describe("TicketView", () => {
  beforeEach(() => {
    api.mockReset();
  });

  it("shows an overdue warning and the history", () => {
    render(<TicketView tenancyId="t1" ticket={ticket()} onChange={vi.fn()} />);
    expect(screen.getByRole("heading", { name: /Kitchen tap leaking/ })).toBeInTheDocument();
    expect(screen.getByText(/No response yet/)).toBeInTheDocument();
    expect(screen.getByText("reported this")).toBeInTheDocument();
  });

  it("lets the landlord mark it fixed with a cost", async () => {
    const onChange = vi.fn();
    api.mockResolvedValue(ticket());
    render(<TicketView tenancyId="t1" ticket={ticket({ acknowledge: true, start: true, resolve: true })} onChange={onChange} />);
    await userEvent.click(screen.getByRole("button", { name: "Mark as fixed" }));
    await userEvent.type(screen.getByLabelText("Message"), "Washer replaced");
    await userEvent.type(screen.getByLabelText(/Cost/), "450");
    await userEvent.click(screen.getByRole("button", { name: "Mark as fixed" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/repairs/r1/resolve", {
      method: "POST",
      json: { message: "Washer replaced", costPaise: 45000, costBorneBy: "LANDLORD" },
    });
    expect(onChange).toHaveBeenCalled();
  });

  it("needs a reason to reopen", async () => {
    render(<TicketView tenancyId="t1" ticket={ticket({ close: true, reopen: true })} onChange={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Not fixed" }));
    await userEvent.click(screen.getAllByRole("button", { name: "Not fixed" })[0]);
    expect(screen.getByText("Please add a short explanation.")).toBeInTheDocument();
    expect(api).not.toHaveBeenCalled();
  });
});
