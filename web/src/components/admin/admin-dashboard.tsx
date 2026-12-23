"use client";

import { ScrollRegion } from "@/components/ui/scroll-region";
import { useState, type FormEvent, type ReactNode } from "react";
import { PageHeader } from "@/components/layout/app-shell";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Input } from "@/components/ui/field";
import { PageSpinner } from "@/components/ui/spinner";
import { statusLabel, type AdminAction, type Overview, type SystemStatus, type UserPage, type UserRow } from "@/lib/admin/types";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime, formatPaise } from "@/lib/format";
import { useApiResource } from "@/lib/use-api";

/** Platform health, usage counts and account suspension. No tenancy content is shown or reachable here. */
export function AdminDashboard() {
  const overview = useApiResource<Overview>("/api/v1/admin/overview");
  const system = useApiResource<SystemStatus>("/api/v1/admin/system");
  const actions = useApiResource<AdminAction[]>("/api/v1/admin/actions");

  if ((overview.loading && !overview.data) || (system.loading && !system.data)) return <PageSpinner label="Loading the admin panel" />;
  if (overview.error || system.error || !overview.data || !system.data) {
    return <Alert tone="danger" title="Couldn't load the admin panel">{overview.error ?? system.error}</Alert>;
  }
  const o = overview.data;
  const s = system.data;
  return (
    <div className="space-y-8">
      <PageHeader eyebrow="Administration" title="Rentora at a glance" description={`${s.environment} · version ${s.version} · up since ${formatDateTime(s.startedAt)}`} />

      <section aria-label="System status" className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <StatusTile label="Database" up={s.database.up} detail={s.database.up ? `Schema V${s.schemaVersion} · ${s.database.latencyMillis} ms` : s.database.detail} />
        <StatusTile label="Redis" up={s.redis.up} detail={s.redis.up ? `${s.redis.latencyMillis} ms` : s.redis.detail} />
        <InfoTile label="Payments" value={statusLabel(s.payments)} />
        <InfoTile label="Agreement reader" value={s.ai} />
        <InfoTile label="Photo storage" value={s.storage === "s3" ? "S3-compatible" : "Local disk"} />
        <InfoTile label="Background jobs" value={s.jobsEnabled ? "Running" : "Off"} />
        <InfoTile label="Metrics endpoint" value={s.metricsEnabled ? "On (token required)" : "Off"} />
      </section>

      <section aria-label="Usage" className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
        <Stat label="Accounts" value={o.users.total} note={`${o.users.activeLast30Days} active, ${o.users.newLast30Days} new in 30 days`} />
        <Stat label="Suspended" value={o.users.suspended} />
        <Stat label="Rent settled, 30 days" value={formatPaise(o.payments.settledPaiseLast30Days)} note={`${o.payments.settledLast30Days} payments`} />
        <Stat
          label="Payments needing attention"
          value={o.payments.openOrders + o.payments.awaitingConfirmation}
          note={`${o.payments.openOrders} open online orders, ${o.payments.awaitingConfirmation} awaiting the landlord`}
        />
      </section>

      <div className="grid gap-6 lg:grid-cols-2">
        <SignupChart signups={o.signups} />
        <Card>
          <CardHeader title="Records by status" />
          <CardBody className="grid gap-5 sm:grid-cols-2">
            <StatusCounts title="Tenancies" counts={o.tenanciesByStatus} />
            <StatusCounts title="Inspections" counts={o.inspectionsByStatus} />
            <StatusCounts title="Repairs" counts={o.repairsByStatus} />
            <StatusCounts title="Deposit settlements" counts={o.settlementsByStatus} />
          </CardBody>
        </Card>
      </div>

      <Card>
        <CardHeader title="Agreement explainer" />
        <CardBody className="grid gap-3 text-sm sm:grid-cols-5">
          <Mini label="Agreements" value={o.agreements.documents} />
          <Mini label="Explanations" value={o.agreements.explanations} />
          <Mini label="by AI" value={o.agreements.aiExplanations} />
          <Mini label="Questions" value={o.agreements.questions} />
          <Mini label="AI tokens, 30 days" value={o.agreements.aiTokensLast30Days.toLocaleString("en-IN")} />
        </CardBody>
      </Card>

      <Users onChange={() => { void overview.reload(); void actions.reload(); }} />

      <Card>
        <CardHeader title="Administrator log" description="Every administrator action, newest first. It can't be edited." />
        <CardBody>
          {!actions.data || actions.data.length === 0 ? (
            <p className="text-sm text-ink-soft">No actions yet.</p>
          ) : (
            <ul className="divide-y divide-line text-sm">
              {actions.data.map((a) => (
                <li key={a.id} className="py-2.5">
                  <span className="text-ink">{statusLabel(a.action)}</span>
                  {a.target && <span className="text-ink-soft"> · {a.target}</span>}
                  <span className="block text-ink-faint">
                    {a.detail} · {a.admin}, {formatDateTime(a.createdAt)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </CardBody>
      </Card>
    </div>
  );
}

function StatusTile({ label, up, detail }: { label: string; up: boolean; detail: string }) {
  return (
    <div className="rounded-lg border border-line bg-paper px-4 py-3">
      <p className="text-xs text-ink-faint">{label}</p>
      <p className="mt-1 flex items-center gap-2 text-ink">
        <Badge tone={up ? "success" : "danger"}>{up ? "Up" : "Down"}</Badge>
        <span className="truncate text-sm text-ink-soft">{detail}</span>
      </p>
    </div>
  );
}

function InfoTile({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-line bg-paper px-4 py-3">
      <p className="text-xs text-ink-faint">{label}</p>
      <p className="mt-1 truncate text-sm text-ink">{value}</p>
    </div>
  );
}

function Stat({ label, value, note }: { label: string; value: ReactNode; note?: string }) {
  return (
    <Card>
      <CardBody>
        <p className="text-sm text-ink-soft">{label}</p>
        <p className="mt-1 font-display text-3xl text-ink">{value}</p>
        {note && <p className="mt-1 text-xs text-ink-faint">{note}</p>}
      </CardBody>
    </Card>
  );
}

function Mini({ label, value }: { label: string; value: ReactNode }) {
  return (
    <div>
      <p className="text-ink-faint">{label}</p>
      <p className="text-lg text-ink">{value}</p>
    </div>
  );
}

function StatusCounts({ title, counts }: { title: string; counts: Record<string, number> }) {
  const entries = Object.entries(counts);
  return (
    <div>
      <p className="text-sm font-medium text-ink">{title}</p>
      {entries.length === 0 ? (
        <p className="text-sm text-ink-faint">None yet</p>
      ) : (
        <dl className="mt-1 space-y-0.5 text-sm">
          {entries.map(([status, count]) => (
            <div key={status} className="flex justify-between gap-3">
              <dt className="text-ink-soft">{statusLabel(status)}</dt>
              <dd className="text-ink tabular-nums">{count}</dd>
            </div>
          ))}
        </dl>
      )}
    </div>
  );
}

/** Sign-ups per day for the last two weeks: one series, so no legend; hover or focus a bar for its value. */
function SignupChart({ signups }: { signups: Overview["signups"] }) {
  const [active, setActive] = useState<number | null>(null);
  const max = Math.max(1, ...signups.map((d) => d.count));
  const total = signups.reduce((sum, d) => sum + d.count, 0);
  const label = (day: string) => new Date(`${day}T00:00:00`).toLocaleDateString("en-IN", { day: "numeric", month: "short" });
  const shown = active === null ? null : signups[active];
  return (
    <Card>
      <CardHeader title="New accounts, last 14 days" description={`${total} in total`} />
      <CardBody>
        <p className="h-5 text-sm text-ink-soft" aria-live="polite">
          {shown ? `${label(shown.day)}: ${shown.count} ${shown.count === 1 ? "account" : "accounts"}` : ""}
        </p>
        <div className="mt-2 flex h-36 items-end gap-0.5 border-b border-line" aria-hidden="true">
          {signups.map((d, i) => (
            <div
              key={d.day}
              className="flex h-full flex-1 cursor-default items-end"
              onMouseEnter={() => setActive(i)}
              onMouseLeave={() => setActive(null)}
            >
              <div
                className={cn("w-full rounded-t-[4px] transition-colors", active === i ? "bg-sage-700" : "bg-sage-500")}
                style={{ height: d.count === 0 ? 0 : `${Math.max(4, (d.count / max) * 100)}%` }}
              />
            </div>
          ))}
        </div>
        <div className="mt-1 flex justify-between text-xs text-ink-faint" aria-hidden="true">
          <span>{signups[0] && label(signups[0].day)}</span>
          <span>{signups.at(-1) && label(signups.at(-1)!.day)}</span>
        </div>
        <details className="mt-3 text-sm">
          <summary className="cursor-pointer text-ink-soft">Show as a table</summary>
          <table className="mt-2 w-full">
            <caption className="sr-only">New accounts per day</caption>
            <thead>
              <tr className="text-left text-ink-faint">
                <th scope="col" className="font-normal">Day</th>
                <th scope="col" className="text-right font-normal">Accounts</th>
              </tr>
            </thead>
            <tbody>
              {signups.map((d) => (
                <tr key={d.day}>
                  <td className="text-ink-soft">{label(d.day)}</td>
                  <td className="text-right text-ink tabular-nums">{d.count}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </details>
      </CardBody>
    </Card>
  );
}

function Users({ onChange }: { onChange: () => void }) {
  const { api } = useAuth();
  const [query, setQuery] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const path = `/api/v1/admin/users?size=20&page=${page}${search ? `&query=${encodeURIComponent(search)}` : ""}`;
  const users = useApiResource<UserPage>(path);
  const [suspending, setSuspending] = useState<string | null>(null);
  const [reason, setReason] = useState("");
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function act(user: UserRow, action: "suspend" | "restore") {
    if (action === "suspend" && reason.trim().length === 0) {
      setError("Give a reason. It's kept in the administrator log.");
      return;
    }
    setPending(user.id);
    setError(null);
    try {
      await api<UserRow>(`/api/v1/admin/users/${user.id}/${action}`, {
        method: "POST",
        json: action === "suspend" ? { reason: reason.trim() } : undefined,
      });
      setSuspending(null);
      setReason("");
      await users.reload();
      onChange();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  function submit(e: FormEvent) {
    e.preventDefault();
    setPage(0);
    setSearch(query.trim());
  }

  const data = users.data;
  return (
    <Card>
      <CardHeader title="Accounts" description="Suspending ends the person's sessions at once and stops them logging in." />
      <CardBody className="space-y-4">
        <form onSubmit={submit} className="flex gap-2" role="search">
          <label htmlFor="admin-user-search" className="sr-only">Search accounts</label>
          <Input id="admin-user-search" value={query} placeholder="Email or name" onChange={(e) => setQuery(e.target.value)} />
          <Button type="submit" variant="secondary">Search</Button>
        </form>
        {error && <Alert tone="danger">{error}</Alert>}
        {users.error && <Alert tone="danger">{users.error}</Alert>}
        {data && (
          <ScrollRegion label="Accounts">
            <table className="w-full text-sm">
              <caption className="sr-only">Accounts</caption>
              <thead className="bg-parchment text-left text-ink-soft">
                <tr>
                  <th scope="col" className="px-3 py-2 font-medium">Account</th>
                  <th scope="col" className="px-3 py-2 font-medium">Joined</th>
                  <th scope="col" className="px-3 py-2 font-medium">Last login</th>
                  <th scope="col" className="px-3 py-2 text-right font-medium">Tenancies</th>
                  <th scope="col" className="px-3 py-2 font-medium"><span className="sr-only">Actions</span></th>
                </tr>
              </thead>
              <tbody>
                {data.users.map((u) => (
                  <tr key={u.id} className="border-t border-line align-top">
                    <td className="px-3 py-2.5">
                      <p className="text-ink">{u.displayName ?? "No name yet"}</p>
                      <p className="text-ink-faint">{u.email}</p>
                      {u.admin && <Badge tone="info">Administrator</Badge>}
                      {u.suspendedAt && (
                        <p className="mt-1 text-danger">Suspended {formatDateTime(u.suspendedAt)}: {u.suspendedReason}</p>
                      )}
                    </td>
                    <td className="px-3 py-2.5 whitespace-nowrap text-ink-soft">{formatDateTime(u.createdAt)}</td>
                    <td className="px-3 py-2.5 whitespace-nowrap text-ink-soft">{u.lastLoginAt ? formatDateTime(u.lastLoginAt) : "Never"}</td>
                    <td className="px-3 py-2.5 text-right text-ink tabular-nums">{u.tenancies}</td>
                    <td className="px-3 py-2.5 text-right">
                      {u.admin ? null : u.suspendedAt ? (
                        <Button size="sm" variant="secondary" loading={pending === u.id} onClick={() => void act(u, "restore")}>
                          Restore
                        </Button>
                      ) : suspending === u.id ? (
                        <div className="flex min-w-64 flex-col gap-2">
                          <label htmlFor={`reason-${u.id}`} className="sr-only">Reason for suspending {u.email}</label>
                          <Input id={`reason-${u.id}`} value={reason} maxLength={300} placeholder="Reason" onChange={(e) => setReason(e.target.value)} />
                          <div className="flex justify-end gap-2">
                            <Button size="sm" variant="ghost" onClick={() => { setSuspending(null); setReason(""); setError(null); }}>
                              Cancel
                            </Button>
                            <Button size="sm" variant="danger" loading={pending === u.id} onClick={() => void act(u, "suspend")}>
                              Suspend account
                            </Button>
                          </div>
                        </div>
                      ) : (
                        <Button size="sm" variant="ghost" onClick={() => { setSuspending(u.id); setError(null); }}>
                          Suspend
                        </Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <div className="mt-3 flex items-center justify-between text-sm text-ink-soft">
              <span>
                {data.total === 0 ? "No accounts match." : `${data.page * data.size + 1}–${Math.min(data.total, (data.page + 1) * data.size)} of ${data.total}`}
              </span>
              <div className="flex gap-2">
                <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</Button>
                <Button size="sm" variant="secondary" disabled={(page + 1) * data.size >= data.total} onClick={() => setPage((p) => p + 1)}>Next</Button>
              </div>
            </div>
          </ScrollRegion>
        )}
      </CardBody>
    </Card>
  );
}
