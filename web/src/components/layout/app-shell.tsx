"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { Logo } from "@/components/ui/logo";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { NotificationBell } from "@/components/notifications/notification-bell";
import { TermsGate } from "@/components/legal/terms-gate";

const NAV = [{ href: "/app", label: "Home", exact: true }];

/** Signed-in chrome: top bar with navigation and account menu, centered content column. */
export function AppShell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const { user } = useAuth();
  return (
    <div className="flex min-h-full flex-1 flex-col">
      <header className="sticky top-0 z-20 border-b border-line bg-ivory/90 backdrop-blur supports-[backdrop-filter]:bg-ivory/75">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center gap-8 px-5 sm:px-8">
          <Logo href="/app" />
          <nav className="hidden items-center gap-1 sm:flex" aria-label="Main">
            {NAV.map((item) => {
              const active = item.exact ? pathname === item.href : pathname.startsWith(item.href);
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  aria-current={active ? "page" : undefined}
                  className={cn(
                    "rounded-md px-3 py-1.5 text-sm transition-colors",
                    active ? "bg-parchment text-ink" : "text-ink-soft hover:text-ink",
                  )}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
          <div className="ml-auto flex items-center gap-2">
            <NotificationBell />
            <AccountMenu />
          </div>
        </div>
      </header>
      <main className="mx-auto w-full max-w-6xl flex-1 px-5 py-8 sm:px-8 sm:py-12">
        {user && !user.termsAccepted ? <TermsGate /> : children}
      </main>
    </div>
  );
}

function AccountMenu() {
  const { user, signOut } = useAuth();
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent | KeyboardEvent) => {
      if (e instanceof KeyboardEvent ? e.key === "Escape" : !ref.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", close);
    document.addEventListener("keydown", close);
    return () => {
      document.removeEventListener("mousedown", close);
      document.removeEventListener("keydown", close);
    };
  }, [open]);

  const name = user?.displayName || user?.email || "";
  return (
    <div className="relative" ref={ref}>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        aria-expanded={open}
        aria-haspopup="menu"
        className="flex items-center gap-2.5 rounded-full py-1 pr-3 pl-1 text-sm text-ink hover:bg-parchment"
      >
        <Avatar name={name} />
        <span className="hidden max-w-40 truncate sm:inline">{user?.displayName || user?.email}</span>
      </button>
      {open && (
        <div
          role="menu"
          className="absolute right-0 mt-2 w-60 overflow-hidden rounded-xl border border-line bg-paper py-1 shadow-[0_12px_32px_rgb(22_35_58/0.12)]"
        >
          <div className="border-b border-line px-4 py-3">
            <p className="truncate text-sm font-medium text-ink">{user?.displayName || "Your account"}</p>
            <p className="truncate text-xs text-ink-faint">{user?.email}</p>
          </div>
          <Link role="menuitem" href="/app/profile" onClick={() => setOpen(false)} className="block px-4 py-2.5 text-sm text-ink hover:bg-parchment">
            Profile
          </Link>
          {user?.admin && (
            <Link role="menuitem" href="/app/admin" onClick={() => setOpen(false)} className="block px-4 py-2.5 text-sm text-ink hover:bg-parchment">
              Admin
            </Link>
          )}
          <button
            role="menuitem"
            type="button"
            className="block w-full px-4 py-2.5 text-left text-sm text-ink hover:bg-parchment"
            onClick={async () => {
              setOpen(false);
              await signOut().catch(() => undefined);
              router.replace("/login");
            }}
          >
            Log out
          </button>
        </div>
      )}
    </div>
  );
}

export function Avatar({ name, className }: { name: string; className?: string }) {
  const initials = name
    .split(/[\s@.]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase())
    .join("");
  return (
    <span
      aria-hidden="true"
      className={cn(
        "inline-flex size-8 items-center justify-center rounded-full bg-sage-100 font-display text-[13px] text-sage-900",
        className,
      )}
    >
      {initials || "·"}
    </span>
  );
}

export function PageHeader({
  eyebrow,
  title,
  description,
  actions,
}: {
  eyebrow?: ReactNode;
  title: ReactNode;
  description?: ReactNode;
  actions?: ReactNode;
}) {
  return (
    <div className="mb-8 flex flex-wrap items-end justify-between gap-4 sm:mb-10">
      <div className="min-w-0">
        {eyebrow && <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">{eyebrow}</p>}
        <h1 className="mt-1 text-3xl leading-tight text-ink sm:text-4xl">{title}</h1>
        {description && <p className="mt-2 max-w-2xl text-ink-soft">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-3">{actions}</div>}
    </div>
  );
}
