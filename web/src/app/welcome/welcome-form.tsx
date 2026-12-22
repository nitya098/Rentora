"use client";

import { useRouter, useSearchParams } from "next/navigation";
import Link from "next/link";
import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui/button";
import { Field, Input, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { safeNextPath } from "@/lib/auth/redirect";
import type { User } from "@/lib/auth/types";
import { TERMS_VERSION } from "@/lib/legal";

/** First-login step: the name the other party will see on reports and invites, and consent to the terms. */
export function WelcomeForm() {
  const router = useRouter();
  const next = safeNextPath(useSearchParams().get("next"));
  const { user, api, updateUser } = useAuth();
  const [name, setName] = useState(user?.displayName ?? "");
  const [error, setError] = useState<string | null>(null);
  const alreadyAccepted = user?.termsAccepted ?? false;
  const [agreed, setAgreed] = useState(alreadyAccepted);
  const [consentError, setConsentError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const trimmed = name.trim();
    setError(trimmed ? null : "Enter your name.");
    setConsentError(agreed ? null : "Agree to the terms and privacy notice to continue.");
    if (!trimmed || !agreed) return;
    setPending(true);
    try {
      let updated = await api<User>("/api/v1/me", { method: "PATCH", json: { displayName: trimmed } });
      if (!updated.termsAccepted) {
        updated = await api<User>("/api/v1/me/terms", { method: "POST", json: { version: TERMS_VERSION } });
      }
      updateUser(updated);
      router.replace(next);
    } catch (e) {
      setError(errorMessage(e));
      setPending(false);
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-6">
      <div>
        <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">Welcome to Rentora</p>
        <h1 className="mt-2 text-[34px] leading-tight text-ink">What should we call you?</h1>
        <p className="mt-2 text-ink-soft">
          Your landlord or tenant sees this name on invites, inspection reports and receipts.
        </p>
      </div>
      <Field id="displayName" label="Full name" error={error}>
        <Input
          {...fieldAria("displayName", error)}
          autoComplete="name"
          maxLength={100}
          placeholder="e.g. Asha Rao"
          value={name}
          onChange={(e) => setName(e.target.value)}
          autoFocus
        />
      </Field>
      {!alreadyAccepted && (
        <div>
          <label className="flex items-start gap-3 text-sm leading-relaxed text-ink-soft">
            <input
              type="checkbox"
              checked={agreed}
              onChange={(e) => setAgreed(e.target.checked)}
              aria-invalid={consentError ? true : undefined}
              aria-describedby={consentError ? "consent-error" : undefined}
              className="mt-1 size-4 shrink-0 accent-sage-600"
            />
            <span>
              I agree to the{" "}
              <Link href="/terms" target="_blank" className="text-sage-700 underline underline-offset-2">terms of use</Link>{" "}
              and have read the{" "}
              <Link href="/privacy" target="_blank" className="text-sage-700 underline underline-offset-2">privacy notice</Link>,
              including that the other party in a tenancy sees what is recorded in it.
            </span>
          </label>
          {consentError && (
            <p id="consent-error" className="mt-2 text-sm text-danger">
              {consentError}
            </p>
          )}
        </div>
      )}
      <Button type="submit" size="lg" className="w-full" loading={pending}>
        Continue
      </Button>
    </form>
  );
}
