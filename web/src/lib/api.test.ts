import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, request } from "./api";

afterEach(() => vi.unstubAllGlobals());

describe("request", () => {
  it("returns undefined for a success without a body, such as 202 Accepted", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(new Response(null, { status: 202 })));
    await expect(request("/api/v1/me/delete/request", { method: "POST" })).resolves.toBeUndefined();
  });

  it("parses JSON bodies and turns problems into ApiError", async () => {
    vi.stubGlobal("fetch", vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ ok: true }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ title: "Tenancy in progress", detail: "End it first." }), { status: 409 })));
    await expect(request("/a")).resolves.toEqual({ ok: true });
    const error = (await request("/b").catch((e: unknown) => e)) as ApiError;
    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(409);
    expect(error.message).toBe("End it first.");
  });
});
