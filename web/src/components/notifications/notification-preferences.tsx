"use client";

import { useState } from "react";
import { Alert } from "@/components/ui/alert";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { Preference } from "@/lib/notifications/types";
import { useApiResource } from "@/lib/use-api";

/** Email on or off per category. In-app notifications always arrive; account emails can't be turned off. */
export function NotificationPreferences() {
  const { api } = useAuth();
  const { data, error, setData } = useApiResource<Preference[]>("/api/v1/me/notification-preferences");
  const [saveError, setSaveError] = useState<string | null>(null);

  async function toggle(p: Preference) {
    setSaveError(null);
    const previous = data;
    setData(data!.map((x) => (x.category === p.category ? { ...x, email: !p.email } : x)));
    try {
      setData(await api<Preference[]>("/api/v1/me/notification-preferences", { method: "PUT", json: [{ category: p.category, email: !p.email }] }));
    } catch (e) {
      setData(previous!);
      setSaveError(errorMessage(e));
    }
  }

  return (
    <Card>
      <CardHeader title="Email notifications" description="Everything also appears under the bell in Rentora, whatever you choose here." />
      <CardBody>
        {error && <Alert tone="danger">{error}</Alert>}
        {saveError && <Alert tone="danger">{saveError}</Alert>}
        {data && (
          <ul className="divide-y divide-line">
            {data.map((p) => (
              <li key={p.category} className="flex items-center justify-between gap-4 py-3">
                <div>
                  <p className="text-ink" id={`pref-${p.category}`}>{p.label}</p>
                  {!p.optional && <p className="text-sm text-ink-faint">Login codes and invitations are always emailed.</p>}
                </div>
                <button
                  type="button"
                  role="switch"
                  aria-checked={p.email}
                  aria-labelledby={`pref-${p.category}`}
                  disabled={!p.optional}
                  onClick={() => void toggle(p)}
                  className={`relative h-6 w-11 shrink-0 rounded-full transition-colors disabled:opacity-50 ${p.email ? "bg-sage-600" : "bg-line"}`}
                >
                  <span className={`absolute top-0.5 left-0.5 size-5 rounded-full bg-white shadow transition-transform ${p.email ? "translate-x-5" : "translate-x-0"}`} />
                  <span className="sr-only">{p.email ? "Email on" : "Email off"}</span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </CardBody>
    </Card>
  );
}
