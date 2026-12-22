import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { safeLink, timeAgo, type NotificationPage } from "@/lib/notifications/types";
import { NotificationBell } from "./notification-bell";

const api = vi.fn();
const push = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api, user: { id: "u1" } }) }));
vi.mock("next/navigation", () => ({ useRouter: () => ({ push }) }));

const page: NotificationPage = {
  unread: 2,
  more: false,
  notifications: [
    { id: "n1", category: "RENT", title: "Receipt R-1 · ₹18,000 for Koramangala", body: "A payment of ₹18,000 has been recorded.",
      link: "/app/tenancies/t1/rent", tenancyId: "t1", createdAt: new Date(Date.now() - 5 * 60_000).toISOString(), read: false },
    { id: "n2", category: "REPAIRS", title: "Repair fixed", body: "The tap was fixed.", link: "https://evil.example/phish",
      tenancyId: null, createdAt: new Date(Date.now() - 3 * 86_400_000).toISOString(), read: true },
  ],
};

describe("NotificationBell", () => {
  beforeEach(() => {
    api.mockReset();
    push.mockReset();
    api.mockImplementation(async (path: string) => {
      if (path === "/api/v1/notifications/unread-count") return { unread: 2 };
      if (path === "/api/v1/notifications") return page;
      if (path.endsWith("/read")) return { unread: 1 };
      return undefined;
    });
  });

  it("shows the unread count and opens a notification where it points", async () => {
    render(<NotificationBell />);
    const bell = await screen.findByRole("button", { name: "Notifications, 2 unread" });
    await userEvent.click(bell);
    expect(await screen.findByText("Receipt R-1 · ₹18,000 for Koramangala")).toBeInTheDocument();
    expect(screen.getByText("5 min ago")).toBeInTheDocument();
    await userEvent.click(screen.getByText("Receipt R-1 · ₹18,000 for Koramangala"));
    expect(api).toHaveBeenCalledWith("/api/v1/notifications/n1/read", { method: "POST" });
    expect(push).toHaveBeenCalledWith("/app/tenancies/t1/rent");
  });

  it("never follows a link out of the app", async () => {
    render(<NotificationBell />);
    await userEvent.click(await screen.findByRole("button", { name: /Notifications/ }));
    await userEvent.click(await screen.findByText("Repair fixed"));
    expect(push).not.toHaveBeenCalled();
    expect(safeLink("//evil.example")).toBeNull();
    expect(timeAgo(new Date(Date.now() - 30_000).toISOString())).toBe("just now");
  });
});
