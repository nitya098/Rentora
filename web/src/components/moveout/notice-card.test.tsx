import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { MoveOutOverview } from "@/lib/moveout/types";
import { NoticeCard } from "./notice-card";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api }) }));

const overview = (overrides: Partial<MoveOutOverview> = {}): MoveOutOverview => ({
  active: true, noticePeriodDays: 30, agreedEndDate: null, lastDay: null, notice: null, canGiveNotice: true,
  earliestMoveOutDate: "2027-04-19", moveIn: null, moveOut: null, canStartInspection: false,
  inspectionBlockedReason: "Give notice first, so there's a move-out date.", inspectionOpensOn: null, ...overrides,
});

describe("NoticeCard", () => {
  beforeEach(() => {
    api.mockReset();
  });

  it("won't send a date earlier than the notice period allows", async () => {
    render(<NoticeCard tenancyId="t1" overview={overview()} onChange={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Give notice" }));
    const date = screen.getByLabelText("Last day of the tenancy");
    await userEvent.clear(date);
    await userEvent.type(date, "2027-04-01");
    await userEvent.click(screen.getByRole("button", { name: "Give notice" }));
    expect(screen.getByText(/earliest date is 19 Apr 2027/)).toBeInTheDocument();
    expect(api).not.toHaveBeenCalled();
  });

  it("gives notice for the chosen date", async () => {
    const next = overview({ canGiveNotice: false });
    api.mockResolvedValue(next);
    const onChange = vi.fn();
    render(<NoticeCard tenancyId="t1" overview={overview()} onChange={onChange} />);
    await userEvent.click(screen.getByRole("button", { name: "Give notice" }));
    await userEvent.click(screen.getByRole("button", { name: "Give notice" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/notice", { method: "POST", json: { moveOutDate: "2027-04-19", note: null } });
    expect(onChange).toHaveBeenCalledWith(next);
  });

  it("asks before withdrawing a notice", async () => {
    api.mockResolvedValue(overview());
    render(
      <NoticeCard
        tenancyId="t1"
        overview={overview({
          canGiveNotice: false,
          notice: { id: "n", givenByName: "Asha Rao", givenByRole: "TENANT", givenAt: "2027-03-20T06:30:00Z", moveOutDate: "2027-04-19", note: null, canWithdraw: true },
        })}
        onChange={vi.fn()}
      />,
    );
    expect(screen.getByText("Last day: 19 Apr 2027")).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Withdraw notice" }));
    expect(api).not.toHaveBeenCalled();
    await userEvent.click(screen.getByRole("button", { name: "Yes, withdraw" }));
    expect(api).toHaveBeenCalledWith("/api/v1/tenancies/t1/notice/withdraw", { method: "POST" });
  });
});
