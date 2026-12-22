"use client";

import Link from "next/link";
import { useParams, usePathname } from "next/navigation";
import { TenancyProvider } from "@/components/tenancy/tenancy-context";
import { Alert, Badge } from "@/components/ui/alert";
import { ButtonLink } from "@/components/ui/button";
import { PageSpinner } from "@/components/ui/spinner";
import { cn } from "@/lib/cn";
import { ROLE_LABEL, STATUS_LABEL, STATUS_TONE } from "@/lib/tenancy/labels";
import type { TenancyDetail } from "@/lib/tenancy/types";
import { useApiResource } from "@/lib/use-api";

export default function TenancyLayout({ children }: { children: React.ReactNode }) {
  const { id } = useParams<{ id: string }>();
  const pathname = usePathname();
  const { data, error, loading, notFound, setData, reload } = useApiResource<TenancyDetail>(`/api/v1/tenancies/${id}`);

  if (loading && !data) return <PageSpinner label="Loading tenancy" />;
  if (notFound) {
    return (
      <div className="mx-auto max-w-lg py-16 text-center">
        <h1 className="text-3xl text-ink">Tenancy not found</h1>
        <p className="mt-2 text-ink-soft">It may have been removed, or you may not be part of it.</p>
        <ButtonLink href="/app" variant="secondary" className="mt-6">
          Back to your tenancies
        </ButtonLink>
      </div>
    );
  }
  if (error || !data) return <Alert tone="danger" title="Couldn't load this tenancy">{error}</Alert>;

  const p = data.property;
  const base = `/app/tenancies/${id}`;
  const tabs = [
    { href: base, label: "Overview" },
    { href: `${base}/agreement`, label: "Agreement" },
    { href: `${base}/rent`, label: "Rent" },
    { href: `${base}/repairs`, label: "Repairs" },
    { href: `${base}/inspection`, label: "Move-in" },
    { href: `${base}/move-out`, label: "Move-out" },
    { href: `${base}/settlement`, label: "Deposit" },
    { href: `${base}/rooms`, label: `Rooms (${data.rooms.length})` },
    { href: `${base}/activity`, label: "Activity" },
  ];

  return (
    <TenancyProvider value={{ tenancy: data, setTenancy: setData, reload }}>
      <Link href="/app" className="text-sm text-ink-soft hover:text-ink">
        ← All tenancies
      </Link>
      <header className="mt-4 mb-6 flex flex-wrap items-end justify-between gap-4">
        <div className="min-w-0">
          <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">
            You&apos;re the {ROLE_LABEL[data.myRole].toLowerCase()}
          </p>
          <h1 className="mt-1 text-3xl leading-tight text-ink sm:text-4xl">{p.nickname}</h1>
          <p className="mt-1.5 text-ink-soft">
            {[p.addressLine1, p.locality, p.city].filter(Boolean).join(", ")}
          </p>
        </div>
        <Badge tone={STATUS_TONE[data.status]}>{STATUS_LABEL[data.status]}</Badge>
      </header>
      <nav aria-label="Tenancy sections" className="mb-8 flex gap-1 overflow-x-auto border-b border-line">
        {tabs.map((tab) => {
          const active = tab.href === base ? pathname === base : pathname.startsWith(tab.href);
          return (
            <Link
              key={tab.href}
              href={tab.href}
              aria-current={active ? "page" : undefined}
              className={cn(
                "-mb-px border-b-2 px-4 py-3 text-sm whitespace-nowrap transition-colors",
                active ? "border-sage-600 font-medium text-ink" : "border-transparent text-ink-soft hover:text-ink",
              )}
            >
              {tab.label}
            </Link>
          );
        })}
      </nav>
      {children}
    </TenancyProvider>
  );
}
