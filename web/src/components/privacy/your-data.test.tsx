import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api";
import { YourData } from "./your-data";

const api = vi.fn();
const download = vi.fn();
const signOut = vi.fn();
const replace = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({
  useAuth: () => ({
    api,
    download,
    signOut,
    user: { email: "asha@example.com", termsVersion: "2026-12", termsAcceptedAt: "2026-12-22T05:00:00Z" },
  }),
}));
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace }) }));

beforeEach(() => {
  api.mockReset();
  download.mockReset();
  signOut.mockReset();
  replace.mockReset();
});

describe("YourData", () => {
  it("downloads the export and shows when the terms were accepted", async () => {
    download.mockResolvedValue(undefined);
    render(<YourData />);
    expect(screen.getByText(/You accepted version 2026-12 on 22 December 2026/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Download my data" }));
    expect(download).toHaveBeenCalledWith("/api/v1/me/export", "rentora-data.zip");
  });

  it("explains which tenancy blocks deletion and sends no code", async () => {
    api.mockResolvedValueOnce({
      allowed: false,
      blocking: [{ tenancyId: "t1", property: "Koramangala 1BHK", status: "ACTIVE" }],
      draftsToCancel: [],
    });
    render(<YourData />);
    await userEvent.click(screen.getByRole("button", { name: "Delete my account…" }));
    expect(await screen.findByRole("link", { name: "Koramangala 1BHK" })).toHaveAttribute("href", "/app/tenancies/t1");
    expect(screen.getByText(/\(active\)/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Email me a code" })).not.toBeInTheDocument();
    expect(api).toHaveBeenCalledTimes(1);
  });

  it("deletes after the emailed code, then signs out", async () => {
    api
      .mockResolvedValueOnce({ allowed: true, blocking: [], draftsToCancel: [{ tenancyId: "d1", property: "HSR 2BHK", status: "DRAFT" }] })
      .mockResolvedValueOnce(undefined) // request code
      .mockRejectedValueOnce(new ApiError({ status: 400, title: "Invalid code", detail: "That code is invalid or has expired. Request a new one." }))
      .mockResolvedValueOnce(undefined); // delete
    signOut.mockResolvedValue(undefined);
    render(<YourData />);
    await userEvent.click(screen.getByRole("button", { name: "Delete my account…" }));
    expect(await screen.findByText(/HSR 2BHK\) will be cancelled/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole("button", { name: "Email me a code" }));
    expect(api).toHaveBeenLastCalledWith("/api/v1/me/delete/request", { method: "POST" });

    const first = await screen.findByLabelText(/digit 1/i);
    await userEvent.type(first, "111111");
    expect(await screen.findByText(/invalid or has expired/)).toBeInTheDocument();
    expect(signOut).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole("button", { name: "Delete my account" }));
    expect(api).toHaveBeenLastCalledWith("/api/v1/me/delete", { method: "POST", json: { code: "111111" } });
    await vi.waitFor(() => expect(replace).toHaveBeenCalledWith("/login?deleted=1"));
    expect(signOut).toHaveBeenCalled();
  });
});
