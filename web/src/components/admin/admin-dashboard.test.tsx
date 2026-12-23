import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import type { AdminAction, Overview, SystemStatus, UserPage } from "@/lib/admin/types";
import { AdminDashboard } from "./admin-dashboard";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api }) }));

const overview: Overview = {
  users: { total: 42, activeLast30Days: 30, newLast30Days: 12, suspended: 1 },
  tenanciesByStatus: { ACTIVE: 9, PENDING_CONFIRMATION: 2 },
  inspectionsByStatus: {},
  payments: { settledLast30Days: 7, settledPaiseLast30Days: 12_600_000, openOrders: 1, awaitingConfirmation: 2, webhookEventsLast30Days: 5 },
  repairsByStatus: { OPEN: 3 },
  settlementsByStatus: {},
  agreements: { documents: 4, explanations: 6, aiExplanations: 2, questions: 9, aiTokensLast30Days: 12000 },
  signups: Array.from({ length: 14 }, (_, i) => ({ day: `2027-01-${String(i + 1).padStart(2, "0")}`, count: i % 3 })),
};
const system: SystemStatus = {
  environment: "prod", version: "0.1.0", startedAt: "2027-01-14T00:00:00Z",
  database: { up: true, latencyMillis: 3, detail: "schema V10" }, redis: { up: false, latencyMillis: 2000, detail: "RedisConnectionFailureException" },
  schemaVersion: "10", storage: "s3", payments: "DISABLED", ai: "Built-in reader only", jobsEnabled: true, metricsEnabled: true,
  outbox: { pending: 0, dead: 0, sentLast24Hours: 3, oldestPendingSince: null },
};
const users: UserPage = {
  users: [
    { id: "u1", email: "asha@example.com", displayName: "Asha Rao", createdAt: "2027-01-02T00:00:00Z", lastLoginAt: null, tenancies: 1,
      admin: false, suspendedAt: null, suspendedReason: null },
    { id: "u2", email: "admin@example.com", displayName: "Admin", createdAt: "2027-01-01T00:00:00Z", lastLoginAt: null, tenancies: 0,
      admin: true, suspendedAt: null, suspendedReason: null },
  ],
  page: 0, size: 20, total: 2,
};
const actions: AdminAction[] = [];

describe("AdminDashboard", () => {
  beforeEach(() => {
    api.mockReset();
    api.mockImplementation(async (path: string) => {
      if (path.startsWith("/api/v1/admin/overview")) return overview;
      if (path.startsWith("/api/v1/admin/system")) return system;
      if (path.startsWith("/api/v1/admin/users")) return users;
      if (path.startsWith("/api/v1/admin/actions")) return actions;
      throw new Error(path);
    });
  });

  it("shows health, counts and a sign-up chart with a table view", async () => {
    render(<AdminDashboard />);
    const status = await screen.findByRole("region", { name: "System status" });
    expect(within(status).getByText("Down")).toBeInTheDocument();
    expect(screen.getByText("42")).toBeInTheDocument();
    expect(screen.getByText("₹1,26,000")).toBeInTheDocument();
    expect(screen.getByText("Pending confirmation")).toBeInTheDocument();
    expect(screen.getByRole("table", { name: "New accounts per day" })).toBeInTheDocument();
  });

  it("asks for a reason before suspending, and offers no suspension for administrators", async () => {
    render(<AdminDashboard />);
    const table = await screen.findByRole("table", { name: "Accounts" });
    const adminRow = within(table).getByRole("row", { name: /admin@example.com/ });
    expect(within(adminRow).queryByRole("button", { name: "Suspend" })).toBeNull();
    await userEvent.click(within(table).getByRole("button", { name: "Suspend" }));
    await userEvent.click(screen.getByRole("button", { name: "Suspend account" }));
    expect(screen.getByText(/Give a reason/)).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText("Reason for suspending asha@example.com"), "Spam invites");
    await userEvent.click(screen.getByRole("button", { name: "Suspend account" }));
    expect(api).toHaveBeenCalledWith("/api/v1/admin/users/u1/suspend", { method: "POST", json: { reason: "Spam invites" } });
  });
});
