import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AppShell } from "./app-shell";

const signOut = vi.fn();
const api = vi.fn();
vi.mock("next/navigation", () => ({ usePathname: () => "/app", useRouter: () => ({ replace: vi.fn(), push: vi.fn() }) }));
vi.mock("@/lib/auth/auth-context", () => ({
  useAuth: () => ({
    status: "authenticated",
    user: { id: "u1", email: "asha@example.com", displayName: "Asha Rao", admin: true, termsAccepted: true },
    api,
    signOut,
  }),
}));

beforeEach(() => {
  api.mockReset();
  api.mockResolvedValue({ unread: 0, notifications: [], more: false });
});

describe("AppShell", () => {
  it("gives the main content an id the skip link can move focus to", () => {
    render(<AppShell>content</AppShell>);
    const main = screen.getByRole("main");
    expect(main).toHaveAttribute("id", "main-content");
    expect(main).toHaveAttribute("tabindex", "-1");
  });

  it("names the account button after the person, and works as a menu from the keyboard", async () => {
    const user = userEvent.setup();
    render(<AppShell>content</AppShell>);
    const button = screen.getByRole("button", { name: "Asha Rao, account menu" });
    expect(button).toHaveAttribute("aria-haspopup", "menu");

    button.focus();
    await user.keyboard("{Enter}");
    const menu = screen.getByRole("menu", { name: "Account" });
    expect(button).toHaveAttribute("aria-expanded", "true");
    expect(button).toHaveAttribute("aria-controls", menu.id);
    expect(screen.getByRole("menuitem", { name: "Profile" })).toHaveFocus();

    await user.keyboard("{ArrowDown}");
    expect(screen.getByRole("menuitem", { name: "Admin" })).toHaveFocus();
    await user.keyboard("{ArrowDown}");
    expect(screen.getByRole("menuitem", { name: "Log out" })).toHaveFocus();
    await user.keyboard("{ArrowDown}");
    expect(screen.getByRole("menuitem", { name: "Profile" })).toHaveFocus(); // wraps
    await user.keyboard("{End}");
    expect(screen.getByRole("menuitem", { name: "Log out" })).toHaveFocus();

    await user.keyboard("{Escape}");
    expect(screen.queryByRole("menu")).not.toBeInTheDocument();
    expect(button).toHaveFocus();
  });

  it("opens the menu with the down arrow, and Tab closes it", async () => {
    const user = userEvent.setup();
    render(<AppShell>content</AppShell>);
    screen.getByRole("button", { name: "Asha Rao, account menu" }).focus();
    await user.keyboard("{ArrowDown}");
    expect(screen.getByRole("menuitem", { name: "Profile" })).toHaveFocus();
    await user.tab();
    expect(screen.queryByRole("menu")).not.toBeInTheDocument();
  });
});
