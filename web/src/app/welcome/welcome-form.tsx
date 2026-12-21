"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Button } from "@/components/ui/button";
import { Field, Input, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { safeNextPath } from "@/lib/auth/redirect";
import type { User } from "@/lib/auth/types";

/** First-login step: ask for the name the other party will see on reports and invites. */
export function WelcomeForm() {
  const router = useRouter();
  const next = safeNextPath(useSearchParams().get("next"));
  const { user, api, updateUser } = useAuth();
  const [name, setName] = useState(user?.displayName ?? "");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const trimmed = name.trim();
    if (!trimmed) {
      setError("Enter your name.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const updated = await api<User>("/api/v1/me", { method: "PATCH", json: { displayName: trimmed } });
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
      <Button type="submit" size="lg" className="w-full" loading={pending}>
        Continue
      </Button>
    </form>
  );
}
