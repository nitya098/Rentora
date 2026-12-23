"use client";

import { useEffect, useState } from "react";
import { Button } from "@/components/ui/button";
import { CLIENT_HEADER, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { Session } from "@/lib/auth/types";
import { leave, timeLeft } from "@/lib/demo/demo";

/**
 * Always visible in a demo sandbox: says it's a demo, who you are, how long is left, and lets you switch sides or
 * end it. When time runs out the sandbox is deleted, so the bar leaves the app and says so.
 */
export function DemoBar() {
  const { user, api, signIn } = useAuth();
  const [now, setNow] = useState(() => Date.now());
  const [pending, setPending] = useState<"switch" | "end" | null>(null);
  const [error, setError] = useState<string | null>(null);
  const demo = user?.demo;

  useEffect(() => {
    if (!demo) return;
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, [demo]);

  const expired = demo ? new Date(demo.expiresAt).getTime() <= now : false;
  useEffect(() => {
    if (!expired) return;
    // The server already treats the accounts as gone; a full page load drops the in-memory session.
    leave("/demo?ended=expired");
  }, [expired]);

  if (!demo) return null;
  const me = demo.role === "TENANT" ? "the tenant" : "the landlord";
  const other = demo.role === "TENANT" ? "landlord" : "tenant";

  async function switchSides() {
    setPending("switch");
    setError(null);
    try {
      signIn(await api<Session>("/api/v1/demo/switch", { method: "POST", headers: CLIENT_HEADER }));
      // Reload so every page shows the other side's view, from the new session.
      window.location.reload();
    } catch (e) {
      setError(errorMessage(e));
      setPending(null);
    }
  }

  async function end() {
    setPending("end");
    setError(null);
    try {
      await api<void>("/api/v1/demo", { method: "DELETE" });
    } catch (e) {
      setError(errorMessage(e));
      setPending(null);
      return;
    }
    // The DELETE cleared the session cookie. A full page load (rather than signOut + router) drops the
    // in-memory token without the app's sign-in guard briefly redirecting to /login.
    leave("/demo?ended=1");
  }

  return (
    <div role="region" aria-label="Demo" className="border-b border-warning/25 bg-warning-soft">
      <div className="mx-auto flex w-full max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-5 py-2.5 text-sm text-ink sm:px-8">
        <p className="min-w-[min(100%,18rem)] flex-1">
          <span className="font-semibold">Demo</span> · You&apos;re {user.displayName}, {me}. Fictional data, deleted in{" "}
          <span className="whitespace-nowrap">{timeLeft(demo.expiresAt, now)}</span>. Nothing here is sent anywhere.
        </p>
        {error && (
          <p role="alert" className="w-full text-danger sm:w-auto">
            {error}
          </p>
        )}
        <div className="flex gap-2">
          <Button size="sm" variant="secondary" onClick={() => void switchSides()} loading={pending === "switch"} disabled={pending !== null}>
            Switch to {demo.otherName} ({other})
          </Button>
          <Button size="sm" variant="ghost" onClick={() => void end()} loading={pending === "end"} disabled={pending !== null}>
            End demo
          </Button>
        </div>
      </div>
    </div>
  );
}
