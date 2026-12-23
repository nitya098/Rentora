import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/lib/api";
import { SessionClient } from "./session-client";
import type { Session } from "./types";

const session = (token: string): Session => ({
  accessToken: token,
  tokenType: "Bearer",
  expiresInSeconds: 900,
  isNewUser: false,
  user: { id: "u1", email: "asha@example.com", displayName: "Asha", createdAt: "2026-12-21T00:00:00Z", admin: false,
    termsAccepted: true, termsVersion: "2026-12", termsAcceptedAt: "2026-12-21T00:00:00Z", currentTermsVersion: "2026-12", demo: null },
});

const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

describe("SessionClient", () => {
  const fetchMock = vi.fn<typeof fetch>();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal("fetch", fetchMock);
  });
  afterEach(() => vi.unstubAllGlobals());

  it("shares one refresh request between concurrent callers", async () => {
    fetchMock.mockResolvedValue(json(200, session("t1")));
    const client = new SessionClient(() => {});

    const [a, b] = await Promise.all([client.refresh(), client.refresh()]);

    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(a?.accessToken).toBe("t1");
    expect(b?.accessToken).toBe("t1");
  });

  it("sends the client header and cookies on refresh", async () => {
    fetchMock.mockResolvedValue(json(200, session("t1")));
    await new SessionClient(() => {}).refresh();

    const [, init] = fetchMock.mock.calls[0];
    expect(init?.credentials).toBe("include");
    expect((init?.headers as Record<string, string>)["X-Rentora-Client"]).toBe("web");
  });

  it("treats a rejected refresh as signed out", async () => {
    fetchMock.mockResolvedValue(json(401, { status: 401, detail: "Your session has expired." }));
    const onChange = vi.fn();

    const result = await new SessionClient(onChange).refresh();

    expect(result).toBeNull();
    expect(onChange).toHaveBeenLastCalledWith(null);
  });

  it("refreshes once and retries when an API call gets 401", async () => {
    const client = new SessionClient(() => {});
    client.setSession(session("expired"));
    fetchMock
      .mockResolvedValueOnce(json(401, { status: 401 }))
      .mockResolvedValueOnce(json(200, session("fresh")))
      .mockResolvedValueOnce(json(200, { ok: true }));

    const result = await client.fetch<{ ok: boolean }>("/api/v1/me");

    expect(result.ok).toBe(true);
    const retryHeaders = fetchMock.mock.calls[2][1]?.headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe("Bearer fresh");
  });

  it("surfaces the API's user-facing message", async () => {
    const client = new SessionClient(() => {});
    client.setSession(session("t"));
    fetchMock.mockImplementation(async () => json(429, { status: 429, detail: "Too many attempts." }));

    await expect(client.fetch("/api/v1/me")).rejects.toThrow(ApiError);
    await expect(client.fetch("/api/v1/me")).rejects.toThrow("Too many attempts.");
  });

  it("downloads files with the server's filename, refreshing once on 401", async () => {
    const client = new SessionClient(() => {});
    client.setSession(session("expired"));
    fetchMock
      .mockResolvedValueOnce(json(401, { status: 401 }))
      .mockResolvedValueOnce(json(200, session("fresh")))
      .mockResolvedValueOnce(
        new Response("%PDF-1.7", {
          status: 200,
          headers: { "Content-Type": "application/pdf", "Content-Disposition": 'attachment; filename="rentora-move-in-hsr.pdf"' },
        }),
      );

    const { blob, filename } = await client.download("/api/v1/x/report.pdf");

    expect(filename).toBe("rentora-move-in-hsr.pdf");
    expect(await blob.text()).toBe("%PDF-1.7");
    const headers = fetchMock.mock.calls[2][1]?.headers as Record<string, string>;
    expect(headers.Authorization).toBe("Bearer fresh");
  });
});
