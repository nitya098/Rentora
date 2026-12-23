import { CLIENT_HEADER, request } from "@/lib/api";
import type { Api } from "@/lib/api/types";
import type { Session } from "@/lib/auth/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type DemoInfo = Api<"DemoInfo">;
export type DemoRole = Api<"DemoStartRequest">["role"];

export function demoInfo(): Promise<DemoInfo> {
  return request<DemoInfo>("/api/v1/demo");
}

/** Creates a demo sandbox and returns a session in it (the refresh cookie is set by the response). */
export function startDemo(role: DemoRole): Promise<Session> {
  return request<Session>("/api/v1/demo", { method: "POST", headers: CLIENT_HEADER, json: { role } });
}

/** "1 h 52 min", "8 min", "less than a minute". */
export function timeLeft(expiresAt: string, now = Date.now()): string {
  const minutes = Math.floor((new Date(expiresAt).getTime() - now) / 60_000);
  if (minutes < 1) return "less than a minute";
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h > 0 ? `${h} h ${m} min` : `${m} min`;
}

/** Leaves the app with a full page load, so nothing of the demo session survives in memory. */
export function leave(url: string) {
  window.location.replace(url);
}
