"use client";

import { useState, type FormEvent } from "react";
import { PageHeader } from "@/components/layout/app-shell";
import { NotificationPreferences } from "@/components/notifications/notification-preferences";
import { YourData } from "@/components/privacy/your-data";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { User } from "@/lib/auth/types";

const dateFormat = new Intl.DateTimeFormat("en-IN", { dateStyle: "long" });

export default function ProfilePage() {
  const { user, api, updateUser } = useAuth();
  const [name, setName] = useState(user?.displayName ?? "");
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);
  const [pending, setPending] = useState(false);

  async function save(event: FormEvent) {
    event.preventDefault();
    const trimmed = name.trim();
    if (!trimmed) {
      setError("Enter your name.");
      return;
    }
    setPending(true);
    setError(null);
    setSaved(false);
    try {
      const updated = await api<User>("/api/v1/me", { method: "PATCH", json: { displayName: trimmed } });
      updateUser(updated);
      setName(updated.displayName ?? "");
      setSaved(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  if (!user) return null;
  return (
    <div className="max-w-2xl">
      <PageHeader eyebrow="Account" title="Your profile" />
      <Card>
        <CardHeader title="Personal details" description="Shown to the other party on invites, reports and receipts." />
        <CardBody>
          <form onSubmit={save} noValidate className="space-y-5">
            <Field id="displayName" label="Full name" error={error}>
              <Input
                {...fieldAria("displayName", error)}
                autoComplete="name"
                maxLength={100}
                value={name}
                onChange={(e) => {
                  setName(e.target.value);
                  setSaved(false);
                }}
              />
            </Field>
            <Field id="email" label="Email" hint="You log in with codes sent to this address.">
              <Input {...fieldAria("email", null, true)} value={user.email} disabled readOnly />
            </Field>
            {saved && <Alert tone="success">Your name has been updated.</Alert>}
            <div className="flex items-center justify-between gap-4 pt-1">
              <p className="text-sm text-ink-faint">Member since {dateFormat.format(new Date(user.createdAt))}</p>
              <Button type="submit" loading={pending}>
                Save changes
              </Button>
            </div>
          </form>
        </CardBody>
      </Card>
      <div className="mt-6">
        <NotificationPreferences />
      </div>
      <div className="mt-6">
        <YourData />
      </div>
    </div>
  );
}
