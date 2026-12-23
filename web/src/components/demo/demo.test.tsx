import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { timeLeft } from "@/lib/demo/demo";
import { DemoBar } from "./demo-bar";
import { DemoStart } from "./demo-start";

const leave = vi.fn();
vi.mock("@/lib/demo/demo", async (importOriginal) => ({ ...(await importOriginal<typeof import("@/lib/demo/demo")>()), leave: (u: string) => leave(u) }));

const api = vi.fn();
const signIn = vi.fn();
const signOut = vi.fn();
const replace = vi.fn();
let user: Record<string, unknown> | null = null;
let search = new URLSearchParams();
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace }), useSearchParams: () => search }));
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ user, api, signIn, signOut }) }));

const request = vi.fn();
vi.mock("@/lib/api", async (importOriginal) => ({ ...(await importOriginal<typeof import("@/lib/api")>()), request: (...a: unknown[]) => request(...a) }));

beforeEach(() => {
  api.mockReset();
  signIn.mockReset();
  signOut.mockReset().mockResolvedValue(undefined);
  replace.mockReset();
  leave.mockReset();
  request.mockReset();
  user = null;
  search = new URLSearchParams();
});

describe("timeLeft", () => {
  it("reads naturally", () => {
    const now = Date.parse("2027-01-01T10:00:00Z");
    expect(timeLeft("2027-01-01T11:52:30Z", now)).toBe("1 h 52 min");
    expect(timeLeft("2027-01-01T10:08:00Z", now)).toBe("8 min");
    expect(timeLeft("2027-01-01T10:00:20Z", now)).toBe("less than a minute");
  });
});

describe("DemoStart", () => {
  it("starts a sandbox on the chosen side and opens its tenancy", async () => {
    request.mockImplementation((path: string, init?: { method?: string; json?: unknown }) =>
      Promise.resolve(init?.method === "POST" ? { accessToken: "t", user: { demo: { role: "LANDLORD" } } } : { enabled: true, lifetimeMinutes: 120 }));
    api.mockResolvedValue([{ id: "t1" }]);
    render(<DemoStart />);
    const start = await screen.findByRole("button", { name: "Start as Ravi" });
    expect(screen.getByText(/deleted after 2 hours/)).toBeInTheDocument();
    expect(screen.getByText(/No emails are sent/)).toBeInTheDocument();
    await userEvent.click(start);
    expect(request).toHaveBeenCalledWith("/api/v1/demo", expect.objectContaining({ method: "POST", json: { role: "LANDLORD" }, headers: { "X-Rentora-Client": "web" } }));
    expect(signIn).toHaveBeenCalled();
    await vi.waitFor(() => expect(replace).toHaveBeenCalledWith("/app/tenancies/t1"));
  });

  it("signs a real account out before starting", async () => {
    user = { email: "meera@example.com", displayName: "Meera", demo: null };
    request.mockImplementation((path: string, init?: { method?: string }) =>
      Promise.resolve(init?.method === "POST" ? { accessToken: "t" } : { enabled: true, lifetimeMinutes: 120 }));
    api.mockResolvedValue([]);
    render(<DemoStart />);
    expect(await screen.findByText(/signs you out of that account first/)).toBeInTheDocument();
    await userEvent.click(await screen.findByRole("button", { name: "Start as Asha" }));
    expect(signOut).toHaveBeenCalled();
    await vi.waitFor(() => expect(replace).toHaveBeenCalledWith("/app"));
  });

  it("says so when the server has no demo", async () => {
    request.mockResolvedValue({ enabled: false, lifetimeMinutes: 120 });
    render(<DemoStart />);
    expect(await screen.findByText(/isn't switched on for this server/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: /Start as/ })).not.toBeInTheDocument();
  });
});

describe("DemoBar", () => {
  it("shows nothing for real accounts", () => {
    user = { displayName: "Meera", demo: null };
    const { container } = render(<DemoBar />);
    expect(container).toBeEmptyDOMElement();
  });

  it("says who you are and how long is left, and ends the demo", async () => {
    user = { displayName: "Asha Rao", demo: { role: "TENANT", otherName: "Ravi Kumar", expiresAt: new Date(Date.now() + 90 * 60_000).toISOString() } };
    api.mockResolvedValue(undefined);
    render(<DemoBar />);
    const region = screen.getByRole("region", { name: "Demo" });
    expect(region).toHaveTextContent("You're Asha Rao, the tenant");
    expect(region).toHaveTextContent(/deleted in 1 h (29|30) min/);
    expect(screen.getByRole("button", { name: "Switch to Ravi Kumar (landlord)" })).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "End demo" }));
    expect(api).toHaveBeenCalledWith("/api/v1/demo", { method: "DELETE" });
    await vi.waitFor(() => expect(leave).toHaveBeenCalledWith("/demo?ended=1"));
  });

  it("leaves the app when the sandbox has expired", async () => {
    user = { displayName: "Asha Rao", demo: { role: "TENANT", otherName: "Ravi Kumar", expiresAt: new Date(Date.now() - 1000).toISOString() } };
    render(<DemoBar />);
    await vi.waitFor(() => expect(leave).toHaveBeenCalledWith("/demo?ended=expired"));
  });
});
