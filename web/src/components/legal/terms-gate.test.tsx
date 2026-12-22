import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { TERMS_VERSION } from "@/lib/legal";
import { TermsGate } from "./terms-gate";

const api = vi.fn();
const updateUser = vi.fn();
let user: { termsVersion: string | null } = { termsVersion: null };
vi.mock("@/lib/auth/auth-context", () => ({
  useAuth: () => ({ api, updateUser, signOut: vi.fn(), user }),
}));

beforeEach(() => {
  api.mockReset();
  updateUser.mockReset();
});

describe("TermsGate", () => {
  it("records acceptance of the current version", async () => {
    user = { termsVersion: null };
    api.mockResolvedValue({ termsAccepted: true });
    render(<TermsGate />);
    expect(screen.getByText("Before you continue")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "privacy notice" })).toHaveAttribute("href", "/privacy");
    await userEvent.click(screen.getByRole("button", { name: "I agree" }));
    expect(api).toHaveBeenCalledWith("/api/v1/me/terms", { method: "POST", json: { version: TERMS_VERSION } });
    expect(updateUser).toHaveBeenCalledWith({ termsAccepted: true });
  });

  it("says the terms changed for someone who accepted an older version", () => {
    user = { termsVersion: "2025-01" };
    render(<TermsGate />);
    expect(screen.getByText("We've updated our terms")).toBeInTheDocument();
  });
});
