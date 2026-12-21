"use client";

import Link from "next/link";
import { PageHeader } from "@/components/layout/app-shell";
import { Alert, Badge } from "@/components/ui/alert";
import { Button, ButtonLink } from "@/components/ui/button";
import { Card } from "@/components/ui/card";
import { PageSpinner } from "@/components/ui/spinner";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate, formatPaise } from "@/lib/format";
import { ROLE_LABEL, STATUS_LABEL, STATUS_TONE } from "@/lib/tenancy/labels";
import type { TenancySummary } from "@/lib/tenancy/types";
import { useApiResource } from "@/lib/use-api";

const STEPS = [
  {
    title: "Record the flat on day one",
    body: "Walk through each room together, photograph its condition and sign off item by item.",
  },
  {
    title: "Keep rent and repairs in one place",
    body: "Every payment, receipt and repair request lands on a shared timeline both of you can see.",
  },
  {
    title: "Settle the deposit with evidence",
    body: "At move-out, compare before and after photos and agree each deduction line by line.",
  },
];

export default function HomePage() {
  const { user } = useAuth();
  const { data, error, loading, reload } = useApiResource<TenancySummary[]>("/api/v1/tenancies");
  const firstName = user?.displayName?.split(" ")[0];

  return (
    <>
      <PageHeader
        eyebrow="Home"
        title={firstName ? `Good to see you, ${firstName}` : "Welcome to Rentora"}
        description="Your tenancies, and what each one needs from you next."
        actions={data && data.length > 0 ? <ButtonLink href="/app/tenancies/new">New tenancy</ButtonLink> : undefined}
      />
      {loading && !data ? (
        <PageSpinner label="Loading tenancies" />
      ) : error ? (
        <Alert tone="danger" title="Couldn't load your tenancies">
          {error}{" "}
          <Button variant="ghost" size="sm" onClick={() => void reload()}>
            Try again
          </Button>
        </Alert>
      ) : data && data.length > 0 ? (
        <ul className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {data.map((t) => (
            <li key={t.id}>
              <TenancyCard tenancy={t} />
            </li>
          ))}
        </ul>
      ) : (
        <EmptyState />
      )}
    </>
  );
}

function TenancyCard({ tenancy: t }: { tenancy: TenancySummary }) {
  return (
    <Link href={`/app/tenancies/${t.id}`} className="group block h-full">
      <Card className="flex h-full flex-col p-6 transition-colors group-hover:border-line-strong">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <h2 className="truncate text-2xl text-ink">{t.propertyNickname}</h2>
            <p className="mt-0.5 text-sm text-ink-soft">
              {t.city} · You&apos;re the {ROLE_LABEL[t.myRole].toLowerCase()}
            </p>
          </div>
          <Badge tone={STATUS_TONE[t.status]}>{STATUS_LABEL[t.status]}</Badge>
        </div>
        <dl className="mt-6 grid grid-cols-2 gap-4 border-t border-line pt-5 text-sm">
          <div>
            <dt className="text-ink-faint">Rent</dt>
            <dd className="mt-0.5 font-medium text-ink">{formatPaise(t.monthlyRentPaise)} / month</dd>
          </div>
          <div>
            <dt className="text-ink-faint">Starts</dt>
            <dd className="mt-0.5 font-medium text-ink">{formatDate(t.startDate)}</dd>
          </div>
          <div className="col-span-2">
            <dt className="text-ink-faint">With</dt>
            <dd className="mt-0.5 text-ink">{t.otherMembers.length ? t.otherMembers.join(", ") : "Nobody yet: invite them"}</dd>
          </div>
        </dl>
        {t.needsMyConfirmation && (
          <p className="mt-5 rounded-lg bg-warning-soft px-3.5 py-2.5 text-sm text-warning">
            The details changed. Review and confirm them.
          </p>
        )}
      </Card>
    </Link>
  );
}

function EmptyState() {
  return (
    <div className="space-y-8">
      <Card className="flex flex-col items-start gap-5 p-8 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h2 className="text-2xl text-ink">Start your first tenancy</h2>
          <p className="mt-1 max-w-xl text-ink-soft">
            Add the property and the terms from your agreement, then invite your landlord or tenant to confirm them.
            Got an invite link instead? Just open it.
          </p>
        </div>
        <ButtonLink href="/app/tenancies/new" size="lg">
          New tenancy
        </ButtonLink>
      </Card>
      <ol className="grid grid-cols-1 gap-4 md:grid-cols-3">
        {STEPS.map((step, i) => (
          <li key={step.title} className="border-t border-line-strong pt-5">
            <span className="font-display text-sm text-sage-600">0{i + 1}</span>
            <h3 className="mt-2 text-lg text-ink">{step.title}</h3>
            <p className="mt-1.5 text-sm leading-relaxed text-ink-soft">{step.body}</p>
          </li>
        ))}
      </ol>
    </div>
  );
}
