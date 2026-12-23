"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useId, useRef, useState } from "react";
import { Spinner } from "@/components/ui/spinner";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { safeLink, timeAgo, type AppNotification, type NotificationPage } from "@/lib/notifications/types";

const POLL_MS = 60_000;

/** The bell in the header: unread count (checked every minute and when the tab regains focus) and the latest few. */
export function NotificationBell() {
  const { api, user } = useAuth();
  const router = useRouter();
  const [unread, setUnread] = useState(0);
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<AppNotification[] | null>(null);
  const [error, setError] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const panelId = useId();

  const refreshCount = useCallback(async () => {
    try {
      const { unread } = await api<{ unread: number }>("/api/v1/notifications/unread-count");
      setUnread(unread);
    } catch {
      // A missed count isn't worth an error message; the next poll tries again.
    }
  }, [api]);

  useEffect(() => {
    if (!user) return;
    // Syncing with the server is what this effect is for.
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void refreshCount();
    const timer = window.setInterval(() => void refreshCount(), POLL_MS);
    const onFocus = () => void refreshCount();
    window.addEventListener("focus", onFocus);
    return () => {
      window.clearInterval(timer);
      window.removeEventListener("focus", onFocus);
    };
  }, [user, refreshCount]);

  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent) => {
      if (box.current && !box.current.contains(e.target as Node)) setOpen(false);
    };
    // Escape closes the panel and puts focus back on the bell.
    const escape = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      setOpen(false);
      trigger.current?.focus();
    };
    document.addEventListener("mousedown", close);
    document.addEventListener("keydown", escape);
    return () => {
      document.removeEventListener("mousedown", close);
      document.removeEventListener("keydown", escape);
    };
  }, [open]);

  async function toggle() {
    const next = !open;
    setOpen(next);
    if (next) {
      setError(false);
      try {
        const page = await api<NotificationPage>("/api/v1/notifications");
        setItems(page.notifications.slice(0, 8));
        setUnread(page.unread);
      } catch {
        setError(true);
      }
    }
  }

  async function openItem(n: AppNotification) {
    setOpen(false);
    if (!n.read) {
      try {
        const { unread } = await api<{ unread: number }>(`/api/v1/notifications/${n.id}/read`, { method: "POST" });
        setUnread(unread);
      } catch {
        // Still go where it points.
      }
    }
    const link = safeLink(n.link);
    if (link) router.push(link);
  }

  async function readAll() {
    await api("/api/v1/notifications/read-all", { method: "POST" });
    setUnread(0);
    setItems((list) => list?.map((n) => ({ ...n, read: true })) ?? null);
  }

  return (
    <div ref={box} className="relative">
      <button
        ref={trigger}
        type="button"
        onClick={() => void toggle()}
        aria-expanded={open}
        aria-controls={open ? panelId : undefined}
        aria-label={unread > 0 ? `Notifications, ${unread} unread` : "Notifications"}
        className="relative flex size-9 items-center justify-center rounded-full text-ink-soft hover:bg-parchment hover:text-ink"
      >
        <svg aria-hidden viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth={1.7} strokeLinecap="round" strokeLinejoin="round">
          <path d="M6 9a6 6 0 1 1 12 0c0 5 2 6.5 2 6.5H4S6 14 6 9Z" />
          <path d="M10 19a2 2 0 0 0 4 0" />
        </svg>
        {unread > 0 && (
          <span className="absolute -top-0.5 -right-0.5 min-w-4.5 rounded-full bg-sage-700 px-1 text-center text-[10px] leading-4.5 font-semibold text-white">
            {unread > 99 ? "99+" : unread}
          </span>
        )}
      </button>
      {open && (
        <div
          id={panelId}
          role="region"
          aria-label="Latest notifications"
          className="absolute right-0 z-30 mt-2 w-[min(22rem,calc(100vw-2rem))] overflow-hidden rounded-xl border border-line bg-paper shadow-lg"
        >
          <div className="flex items-center justify-between border-b border-line px-4 py-3">
            <p className="font-medium text-ink">Notifications</p>
            {unread > 0 && (
              <button type="button" className="text-sm text-sage-700 hover:underline" onClick={() => void readAll()}>
                Mark all read
              </button>
            )}
          </div>
          {error ? (
            <p className="px-4 py-6 text-sm text-ink-soft">Couldn&apos;t load notifications.</p>
          ) : items === null ? (
            <div className="flex justify-center py-6"><Spinner /></div>
          ) : items.length === 0 ? (
            <p className="px-4 py-6 text-sm text-ink-soft">Nothing yet. Updates about rent, inspections, repairs and the deposit appear here.</p>
          ) : (
            <ul className="max-h-[60vh] divide-y divide-line overflow-y-auto">
              {items.map((n) => (
                <li key={n.id}>
                  <button type="button" onClick={() => void openItem(n)} className={cn("block w-full px-4 py-3 text-left hover:bg-parchment", !n.read && "bg-sage-50/60")}>
                    <span className="flex items-start gap-2">
                      {!n.read && (
                        <>
                          <span aria-hidden="true" className="mt-1.5 size-2 shrink-0 rounded-full bg-sage-600" />
                          <span className="sr-only">Unread: </span>
                        </>
                      )}
                      <span className="min-w-0">
                        <span className="block text-sm font-medium text-ink">{n.title}</span>
                        <span className="mt-0.5 line-clamp-2 block text-sm text-ink-soft">{n.body}</span>
                        <span className="mt-1 block text-xs text-ink-faint">{timeAgo(n.createdAt)}</span>
                      </span>
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          )}
          <Link href="/app/notifications" onClick={() => setOpen(false)} className="block border-t border-line px-4 py-2.5 text-center text-sm text-sage-700 hover:bg-parchment">
            See all notifications
          </Link>
        </div>
      )}
    </div>
  );
}
