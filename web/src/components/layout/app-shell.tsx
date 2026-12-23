"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useId, useRef, useState, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from "react";
import { Logo } from "@/components/ui/logo";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { NotificationBell } from "@/components/notifications/notification-bell";
import { TermsGate } from "@/components/legal/terms-gate";
import { MAIN_ID } from "@/components/ui/skip-link";
import { DemoBar } from "@/components/demo/demo-bar";

const NAV = [{ href: "/app", label: "Home", exact: true }];

/** Signed-in chrome: top bar with navigation and account menu, centered content column. */
export function AppShell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const { user } = useAuth();
  return (
    <div className="flex min-h-full flex-1 flex-col">
      <DemoBar />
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
      <main id={MAIN_ID} tabIndex={-1} className="mx-auto w-full max-w-6xl flex-1 px-5 py-8 sm:px-8 sm:py-12">
        {user && !user.termsAccepted ? <TermsGate /> : children}
      </main>
    </div>
  );
}

/**
 * The account menu, following the ARIA menu button pattern: opening it focuses the first item, arrow keys,
 * Home and End move between items, Escape closes it and returns focus to the button, Tab closes it.
 */
function AccountMenu() {
  const { user, signOut } = useAuth();
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const menuId = useId();

  const items = () => [...(ref.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [])];

  useEffect(() => {
    if (!open) return;
    items()[0]?.focus();
    const onPointer = (e: MouseEvent) => {
      if (!ref.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", onPointer);
    return () => document.removeEventListener("mousedown", onPointer);
  }, [open]);

  function close(returnFocus: boolean) {
    setOpen(false);
    if (returnFocus) trigger.current?.focus();
  }

  function onMenuKey(e: ReactKeyboardEvent) {
    const all = items();
    const at = all.indexOf(document.activeElement as HTMLElement);
    const move = (i: number) => {
      e.preventDefault();
      all[(i + all.length) % all.length]?.focus();
    };
    if (e.key === "ArrowDown") move(at + 1);
    else if (e.key === "ArrowUp") move(at - 1);
    else if (e.key === "Home") move(0);
    else if (e.key === "End") move(all.length - 1);
    else if (e.key === "Escape") {
      e.preventDefault();
      close(true);
    } else if (e.key === "Tab") close(false);
  }

  const name = user?.displayName || user?.email || "";
  return (
    <div className="relative" ref={ref}>
      <button
        ref={trigger}
        type="button"
        onClick={() => setOpen((o) => !o)}
        onKeyDown={(e) => {
          if (e.key === "ArrowDown" && !open) {
            e.preventDefault();
            setOpen(true);
          }
        }}
        aria-expanded={open}
        aria-haspopup="menu"
        aria-controls={open ? menuId : undefined}
        className="flex min-h-10 items-center gap-2.5 rounded-full py-1 pr-3 pl-1 text-sm text-ink hover:bg-parchment"
      >
        <Avatar name={name} />
        {/* Named "Asha Rao, account menu": the visible name first (WCAG 2.5.3), and on phones, where only
            the initials show, the same name for screen readers. */}
        <span className="sr-only max-w-40 truncate sm:not-sr-only">{name}</span>
        <span className="sr-only">, account menu</span>
      </button>
      {open && (
        <div
          id={menuId}
          role="menu"
          aria-label="Account"
          onKeyDown={onMenuKey}
          className="absolute right-0 z-40 mt-2 w-60 overflow-hidden rounded-xl border border-line bg-paper py-1 shadow-[0_12px_32px_rgb(22_35_58/0.12)]"
        >
          <div className="border-b border-line px-4 py-3" role="none">
            <p className="truncate text-sm font-medium text-ink">{user?.displayName || "Your account"}</p>
            <p className="truncate text-xs text-ink-faint">{user?.email}</p>
          </div>
          <Link role="menuitem" tabIndex={-1} href="/app/profile" onClick={() => setOpen(false)} className="block px-4 py-2.5 text-sm text-ink hover:bg-parchment focus:bg-parchment">
            Profile
          </Link>
          {user?.admin && (
            <Link role="menuitem" tabIndex={-1} href="/app/admin" onClick={() => setOpen(false)} className="block px-4 py-2.5 text-sm text-ink hover:bg-parchment focus:bg-parchment">
              Admin
            </Link>
          )}
          <button
            role="menuitem"
            tabIndex={-1}
            type="button"
            className="block w-full px-4 py-2.5 text-left text-sm text-ink hover:bg-parchment focus:bg-parchment"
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
