"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { PageHeader } from "@/components/layout/app-shell";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { PageSpinner } from "@/components/ui/spinner";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime } from "@/lib/format";
import { safeLink, type AppNotification, type NotificationPage } from "@/lib/notifications/types";

export default function NotificationsPage() {
  const { api } = useAuth();
  const router = useRouter();
  const [items, setItems] = useState<AppNotification[] | null>(null);
  const [more, setMore] = useState(false);
  const [unread, setUnread] = useState(0);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async (before?: string) => {
    setLoading(true);
    setError(null);
    try {
      const params = new URLSearchParams({ unreadOnly: String(unreadOnly) });
      if (before) params.set("before", before);
      const page = await api<NotificationPage>(`/api/v1/notifications?${params}`);
      setItems((current) => (before && current ? [...current, ...page.notifications] : page.notifications));
      setMore(page.more);
      setUnread(page.unread);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, [api, unreadOnly]);

  useEffect(() => {
    // Loading the list is the page's job; it runs again when the filter changes.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
  }, [load]);

  async function open(n: AppNotification) {
    if (!n.read) {
      const { unread } = await api<{ unread: number }>(`/api/v1/notifications/${n.id}/read`, { method: "POST" });
      setUnread(unread);
      setItems((list) => list?.map((x) => (x.id === n.id ? { ...x, read: true } : x)) ?? null);
    }
    const link = safeLink(n.link);
    if (link) router.push(link);
  }

  async function readAll() {
    await api("/api/v1/notifications/read-all", { method: "POST" });
    setUnread(0);
    setItems((list) => list?.map((x) => ({ ...x, read: true })) ?? null);
  }

  return (
    <div className="max-w-3xl">
      <PageHeader eyebrow="Account" title="Notifications" description={unread ? `${unread} unread` : "You're all caught up."} />
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div role="tablist" aria-label="Show" className="flex gap-2">
          {[false, true].map((only) => (
            <button
              key={String(only)}
              type="button"
              role="tab"
              aria-selected={unreadOnly === only}
              onClick={() => setUnreadOnly(only)}
              className={cn("rounded-full border px-4 py-1.5 text-sm", unreadOnly === only ? "border-sage-600 bg-sage-50 text-sage-900" : "border-line text-ink-soft hover:bg-parchment")}
            >
              {only ? "Unread" : "All"}
            </button>
          ))}
        </div>
        {unread > 0 && <Button variant="secondary" size="sm" onClick={() => void readAll()}>Mark all read</Button>}
      </div>
      {error && <Alert tone="danger">{error}</Alert>}
      {items === null ? (
        <PageSpinner label="Loading notifications" />
      ) : items.length === 0 ? (
        <Card><p className="px-6 py-10 text-center text-ink-soft">{unreadOnly ? "No unread notifications." : "No notifications yet."}</p></Card>
      ) : (
        <Card>
          <ul className="divide-y divide-line">
            {items.map((n) => (
              <li key={n.id}>
                <button type="button" onClick={() => void open(n)} className={cn("block w-full px-6 py-4 text-left hover:bg-parchment", !n.read && "bg-sage-50/60")}>
                  <span className="flex items-start gap-3">
                    <span aria-label={n.read ? undefined : "Unread"} className={cn("mt-2 size-2 shrink-0 rounded-full", n.read ? "bg-transparent" : "bg-sage-600")} />
                    <span className="min-w-0">
                      <span className="block font-medium text-ink">{n.title}</span>
                      <span className="mt-0.5 block text-ink-soft">{n.body}</span>
                      <span className="mt-1 block text-xs text-ink-faint">{formatDateTime(n.createdAt)}</span>
                    </span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </Card>
      )}
      {more && items && (
        <div className="mt-4 flex justify-center">
          <Button variant="secondary" loading={loading} onClick={() => void load(items.at(-1)!.createdAt)}>Show older</Button>
        </div>
      )}
    </div>
  );
}
