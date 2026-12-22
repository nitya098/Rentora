"use client";

import Link from "next/link";
import { useState } from "react";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody } from "@/components/ui/card";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { User } from "@/lib/auth/types";
import { TERMS_EFFECTIVE, TERMS_VERSION } from "@/lib/legal";

/**
 * Shown instead of the app to someone who hasn't accepted the terms in force: an account from before consent
 * was recorded, or one whose terms changed since. Accepting is recorded with the version.
 */
export function TermsGate() {
  const { user, api, updateUser, signOut } = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const updated = user?.termsVersion != null;

  async function accept() {
    setPending(true);
    setError(null);
    try {
      updateUser(await api<User>("/api/v1/me/terms", { method: "POST", json: { version: TERMS_VERSION } }));
    } catch (e) {
      setError(errorMessage(e));
      setPending(false);
    }
  }

  return (
    <div className="mx-auto max-w-xl">
      <Card>
        <CardBody className="space-y-5">
          <div>
            <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">
              {updated ? "We've updated our terms" : "Before you continue"}
            </p>
            <h1 className="mt-2 text-3xl leading-tight text-ink">Our terms and privacy notice</h1>
          </div>
          <p className="leading-relaxed text-ink-soft">
            Please read the{" "}
            <Link href="/terms" target="_blank" className="text-sage-700 underline underline-offset-2">terms of use</Link>{" "}
            and the{" "}
            <Link href="/privacy" target="_blank" className="text-sage-700 underline underline-offset-2">privacy notice</Link>{" "}
            (<span className="whitespace-nowrap">version {TERMS_VERSION}</span>, in force from {TERMS_EFFECTIVE}). They explain what Rentora records, who sees it,
            how long it is kept, and how to download or delete your data.
          </p>
          {error && <Alert tone="danger">{error}</Alert>}
          <div className="flex flex-wrap items-center gap-3">
            <Button onClick={accept} loading={pending}>
              I agree
            </Button>
            <Button variant="ghost" onClick={() => void signOut()}>
              Log out
            </Button>
          </div>
        </CardBody>
      </Card>
    </div>
  );
}
