"use client";

import { useState, type FormEvent, type ReactNode } from "react";
import {
  PropertyFields,
  TermsFields,
  propertyToForm,
  serverFieldErrors,
  termsToForm,
  validateProperty,
  validateTerms,
  type Errors,
} from "@/components/tenancy/tenancy-form-fields";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert } from "@/components/ui/alert";
import { Button, ButtonLink } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { ApiError, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate, formatPaise, ordinal } from "@/lib/format";
import { PROPERTY_TYPE_LABEL } from "@/lib/tenancy/labels";
import type { TenancyDetail } from "@/lib/tenancy/types";

export function Detail({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-sm text-ink-faint">{label}</dt>
      <dd className="mt-0.5 text-ink">{children}</dd>
    </div>
  );
}

/** Rent, deposit and dates. Editable until both sides confirm; any edit asks the others to confirm again. */
export function TermsCard() {
  const { tenancy, setTenancy } = useTenancy();
  const { api } = useAuth();
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState(() => termsToForm(tenancy.terms));
  const [errors, setErrors] = useState<Errors>({});
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const t = tenancy.terms;

  async function save(event: FormEvent) {
    event.preventDefault();
    const { value, errors: found } = validateTerms(form);
    setErrors(found);
    if (!value) return;
    setPending(true);
    setError(null);
    try {
      setTenancy(await api<TenancyDetail>(`/api/v1/tenancies/${tenancy.id}/terms`, { method: "PUT", json: value }));
      setEditing(false);
    } catch (e) {
      if (e instanceof ApiError && e.problem.errors) setErrors(serverFieldErrors(e.problem.errors).terms);
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title="Rent and deposit"
        description={`Version ${tenancy.termsVersion} of the agreed details`}
        action={
          tenancy.editable && !editing ? (
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setForm(termsToForm(tenancy.terms));
                setErrors({});
                setEditing(true);
              }}
            >
              Edit
            </Button>
          ) : undefined
        }
      />
      <CardBody>
        {editing ? (
          <form onSubmit={save} noValidate className="space-y-5">
            <Alert tone="info">Saving changes asks everyone else to confirm the new version.</Alert>
            <TermsFields value={form} onChange={setForm} errors={errors} prefix="edit-terms" />
            {error && <Alert tone="danger">{error}</Alert>}
            <div className="flex justify-end gap-3">
              <Button variant="ghost" onClick={() => setEditing(false)}>
                Cancel
              </Button>
              <Button type="submit" loading={pending}>
                Save changes
              </Button>
            </div>
          </form>
        ) : (
          <dl className="grid gap-5 sm:grid-cols-3">
            <Detail label="Monthly rent">
              <span className="font-display text-2xl">{formatPaise(t.monthlyRentPaise)}</span>
            </Detail>
            <Detail label="Security deposit">
              <span className="font-display text-2xl">{formatPaise(t.securityDepositPaise)}</span>
            </Detail>
            <Detail label="Rent due">{ordinal(t.rentDueDay)} of each month</Detail>
            <Detail label="Starts">{formatDate(t.startDate)}</Detail>
            <Detail label="Ends">{t.endDate ? formatDate(t.endDate) : "Open-ended"}</Detail>
            <Detail label="Notice period">{t.noticePeriodDays} days</Detail>
          </dl>
        )}
      </CardBody>
    </Card>
  );
}

export function PropertyCard() {
  const { tenancy, setTenancy } = useTenancy();
  const { api } = useAuth();
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState(() => propertyToForm(tenancy.property));
  const [errors, setErrors] = useState<Errors>({});
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const p = tenancy.property;

  async function save(event: FormEvent) {
    event.preventDefault();
    const { value, errors: found } = validateProperty(form);
    setErrors(found);
    if (!value) return;
    setPending(true);
    setError(null);
    try {
      setTenancy(await api<TenancyDetail>(`/api/v1/tenancies/${tenancy.id}/property`, { method: "PUT", json: value }));
      setEditing(false);
    } catch (e) {
      if (e instanceof ApiError && e.problem.errors) setErrors(serverFieldErrors(e.problem.errors).property);
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title="Property"
        action={
          tenancy.editable && !editing ? (
            <Button
              variant="secondary"
              size="sm"
              onClick={() => {
                setForm(propertyToForm(tenancy.property));
                setErrors({});
                setEditing(true);
              }}
            >
              Edit
            </Button>
          ) : undefined
        }
      />
      <CardBody>
        {editing ? (
          <form onSubmit={save} noValidate className="space-y-5">
            <PropertyFields value={form} onChange={setForm} errors={errors} prefix="edit-property" />
            {error && <Alert tone="danger">{error}</Alert>}
            <div className="flex justify-end gap-3">
              <Button variant="ghost" onClick={() => setEditing(false)}>
                Cancel
              </Button>
              <Button type="submit" loading={pending}>
                Save changes
              </Button>
            </div>
          </form>
        ) : (
          <dl className="grid gap-5 sm:grid-cols-2">
            <Detail label="Address">
              {p.addressLine1}
              {p.addressLine2 && <>, {p.addressLine2}</>}
              <br />
              {[p.locality, p.city].filter(Boolean).join(", ")}, {p.state} {p.pincode}
            </Detail>
            <Detail label="Type">{PROPERTY_TYPE_LABEL[p.propertyType]}</Detail>
          </dl>
        )}
      </CardBody>
    </Card>
  );
}

/** Explains the single most important thing to do next, with the action right there. */
export function NextStep() {
  const { tenancy, setTenancy } = useTenancy();
  const { api } = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const counterpart = tenancy.myRole === "TENANT" ? "landlord" : "tenant";
  const waitingFor = tenancy.members.filter((m) => !m.confirmedCurrentVersion && !m.isMe).map((m) => m.displayName);

  async function confirm() {
    setPending(true);
    setError(null);
    try {
      setTenancy(
        await api<TenancyDetail>(`/api/v1/tenancies/${tenancy.id}/confirm`, {
          method: "POST",
          json: { termsVersion: tenancy.termsVersion },
        }),
      );
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  if (tenancy.status === "ENDED") {
    return (
      <Alert tone="info" title="This tenancy has ended">
        The deposit is settled. Everything stays here for both of you, read-only.
      </Alert>
    );
  }
  if (tenancy.status === "CANCELLED") {
    return <Alert tone="info" title="This tenancy was cancelled">Nothing more can be changed here.</Alert>;
  }
  if (tenancy.status === "ACTIVE") {
    return (
      <div className="flex flex-col gap-4 rounded-xl border border-sage-300/60 bg-sage-50 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-medium text-sage-900">Both sides confirmed these details</p>
          <p className="mt-0.5 text-sm text-sage-900/80">
            They&apos;re locked as of {tenancy.activatedAt ? formatDate(tenancy.activatedAt) : "now"}. Next, record the
            flat&apos;s condition in the move-in inspection.
          </p>
        </div>
        <ButtonLink href={`/app/tenancies/${tenancy.id}/inspection`} className="shrink-0">
          Go to inspection
        </ButtonLink>
      </div>
    );
  }
  if (!tenancy.iHaveConfirmed) {
    return (
      <div className="flex flex-col gap-4 rounded-xl border border-warning/25 bg-warning-soft px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <p className="font-medium text-warning">Review and confirm the details</p>
          <p className="mt-0.5 text-sm text-ink-soft">
            Check the property, rent and dates below. If something is wrong, edit it; the others will then confirm your version.
          </p>
          {error && <p className="mt-2 text-sm text-danger" role="alert">{error}</p>}
        </div>
        <Button onClick={() => void confirm()} loading={pending} className="shrink-0">
          Confirm version {tenancy.termsVersion}
        </Button>
      </div>
    );
  }
  if (tenancy.status === "DRAFT") {
    return (
      <Alert tone="info" title={`Invite your ${counterpart}`}>
        Share an invite link below. Once they join and confirm the same details, the tenancy becomes active.
      </Alert>
    );
  }
  return (
    <Alert tone="info" title="Waiting for confirmation">
      You&apos;ve confirmed version {tenancy.termsVersion}. Waiting for {waitingFor.join(", ") || "the others"}.
    </Alert>
  );
}

export function CancelCard() {
  const { tenancy, setTenancy } = useTenancy();
  const { api } = useAuth();
  const [asking, setAsking] = useState(false);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  if (!tenancy.editable) return null;

  async function cancel() {
    setPending(true);
    try {
      setTenancy(await api<TenancyDetail>(`/api/v1/tenancies/${tenancy.id}/cancel`, { method: "POST" }));
    } catch (e) {
      setError(errorMessage(e));
      setPending(false);
    }
  }

  return (
    <div className="flex flex-col gap-3 rounded-xl border border-line px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
      <div>
        <p className="font-medium text-ink">Cancel this tenancy</p>
        <p className="text-sm text-ink-soft">For set-ups that won&apos;t go ahead. Invites stop working. This can&apos;t be undone.</p>
        {error && <p className="mt-1 text-sm text-danger" role="alert">{error}</p>}
      </div>
      {asking ? (
        <div className="flex shrink-0 gap-2">
          <Button variant="ghost" size="sm" onClick={() => setAsking(false)}>
            Keep it
          </Button>
          <Button variant="danger" size="sm" loading={pending} onClick={() => void cancel()}>
            Yes, cancel tenancy
          </Button>
        </div>
      ) : (
        <Button variant="danger" size="sm" className="shrink-0" onClick={() => setAsking(true)}>
          Cancel tenancy
        </Button>
      )}
    </div>
  );
}
