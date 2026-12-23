import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api";
import type { InspectionItem } from "@/lib/inspection/types";
import { MarkRestGood } from "./inspection-workspace";

const api = vi.fn();
vi.mock("@/lib/auth/auth-context", () => ({ useAuth: () => ({ api }) }));
vi.mock("@/components/tenancy/tenancy-context", () => ({ useTenancy: () => ({}) }));

const item = (id: string, condition = "NOT_CHECKED") => ({ id, condition, note: null }) as unknown as InspectionItem;

// A block body: an arrow returning the mock would make Vitest run it as a clean-up hook.
beforeEach(() => {
  api.mockReset();
});

describe("MarkRestGood", () => {
  it("records Good for each unchecked item", async () => {
    const onItem = vi.fn();
    api.mockImplementation((path: string) => Promise.resolve({ id: path.split("/").at(-1), condition: "GOOD" }));
    render(<MarkRestGood base="/b" items={[item("a"), item("b", "WORN"), item("c")]} onItem={onItem} />);
    await userEvent.click(screen.getByRole("button", { name: "Mark 2 unchecked as good" }));
    expect(api.mock.calls.map((c) => c[0])).toEqual(["/b/items/a", "/b/items/c"]);
    expect(onItem).toHaveBeenCalledTimes(2);
  });

  it("says why when it can't finish, instead of silently stopping", async () => {
    api.mockRejectedValue(new ApiError({ title: "Edit conflict", status: 409, detail: "Someone else changed this at the same time." } as ConstructorParameters<typeof ApiError>[0]));
    render(<MarkRestGood base="/b" items={[item("a"), item("c")]} onItem={vi.fn()} />);
    await userEvent.click(screen.getByRole("button", { name: "Mark 2 unchecked as good" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Someone else changed this at the same time.");
    expect(api).toHaveBeenCalledTimes(1);
  });
});
