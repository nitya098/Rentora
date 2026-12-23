import { act, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api";
import { AuthProvider } from "@/lib/auth/auth-context";
import { RequireAuth } from "./require-auth";

const replace = vi.fn();
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace }), usePathname: () => "/app/tenancies/t1/rent" }));

const request = vi.fn();
vi.mock("@/lib/api", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/lib/api")>()),
  request: (...a: unknown[]) => request(...a),
}));

const session = { accessToken: "token", user: { id: "u1", email: "asha@example.com", displayName: "Asha", demo: null } };

function app() {
  return render(
    <AuthProvider>
      <RequireAuth>
        <p>Rent page</p>
      </RequireAuth>
    </AuthProvider>,
  );
}

beforeEach(() => {
  replace.mockReset();
  request.mockReset();
});

describe("RequireAuth", () => {
  it("sends a signed-out visitor to the login page", async () => {
    request.mockRejectedValue(new ApiError({ title: "Unauthorized", status: 401 } as ConstructorParameters<typeof ApiError>[0]));
    app();
    await vi.waitFor(() => expect(replace).toHaveBeenCalledWith("/login?next=%2Fapp%2Ftenancies%2Ft1%2Frent"));
  });

  it("doesn't sign anyone out when the API can't be reached, and tries again", async () => {
    request.mockRejectedValue(new TypeError("Failed to fetch"));
    app();
    expect(await screen.findByRole("heading", { name: "Can't reach Rentora" })).toBeInTheDocument();
    expect(replace).not.toHaveBeenCalled();

    request.mockResolvedValue(session);
    await userEvent.click(screen.getByRole("button", { name: "Try again" }));
    expect(await screen.findByText("Rent page")).toBeInTheDocument();
  });

  it("tries again by itself when the connection returns", async () => {
    request.mockRejectedValue(new TypeError("Failed to fetch"));
    app();
    await screen.findByRole("heading", { name: "Can't reach Rentora" });
    request.mockResolvedValue(session);
    act(() => void window.dispatchEvent(new Event("online")));
    expect(await screen.findByText("Rent page")).toBeInTheDocument();
  });
});
