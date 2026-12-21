"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { PageHeader } from "@/components/layout/app-shell";
import {
  PropertyFields,
  TermsFields,
  emptyProperty,
  emptyTerms,
  serverFieldErrors,
  validateProperty,
  validateTerms,
  type Errors,
} from "@/components/tenancy/tenancy-form-fields";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { ApiError, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { LAYOUTS } from "@/lib/tenancy/labels";
import type { Layout, TenancyDetail, TenancyRole } from "@/lib/tenancy/types";

export default function NewTenancyPage() {
  const router = useRouter();
  const { api } = useAuth();
  const [role, setRole] = useState<TenancyRole>("TENANT");
  const [layout, setLayout] = useState<Layout>("BHK_2");
  const [property, setProperty] = useState(emptyProperty);
  const [terms, setTerms] = useState(emptyTerms);
  const [errors, setErrors] = useState<{ property: Errors; terms: Errors }>({ property: {}, terms: {} });
  const [formError, setFormError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const p = validateProperty(property);
    const t = validateTerms(terms);
    setErrors({ property: p.errors, terms: t.errors });
    if (!p.value || !t.value) {
      setFormError("Some details need attention.");
      return;
    }
    setPending(true);
    setFormError(null);
    try {
      const created = await api<TenancyDetail>("/api/v1/tenancies", {
        method: "POST",
        json: { myRole: role, layout, property: p.value, terms: t.value },
      });
      router.push(`/app/tenancies/${created.id}`);
    } catch (e) {
      if (e instanceof ApiError && e.problem.errors) setErrors(serverFieldErrors(e.problem.errors));
      setFormError(errorMessage(e));
      setPending(false);
    }
  }

  return (
    <div className="mx-auto max-w-3xl">
      <Link href="/app" className="text-sm text-ink-soft hover:text-ink">
        ← All tenancies
      </Link>
      <div className="mt-4">
        <PageHeader
          eyebrow="New tenancy"
          title="Set up your rental"
          description="Enter the details from your agreement. The other side reviews and confirms them before anything is locked."
        />
      </div>

      <form onSubmit={submit} noValidate className="space-y-6">
        <Card>
          <CardHeader title="Your role" />
          <CardBody>
            <div className="grid gap-3 sm:grid-cols-2" role="radiogroup" aria-label="Your role">
              {(
                [
                  ["TENANT", "I'm the tenant", "I rent this home and pay the deposit."],
                  ["LANDLORD", "I'm the landlord", "I own this home and hold the deposit."],
                ] as const
              ).map(([value, title, body]) => (
                <ChoiceCard key={value} selected={role === value} onSelect={() => setRole(value)} title={title} body={body} />
              ))}
            </div>
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="The property" />
          <CardBody>
            <PropertyFields value={property} onChange={setProperty} errors={errors.property} />
          </CardBody>
        </Card>

        <Card>
          <CardHeader title="Rent and deposit" description="As written in your rental agreement." />
          <CardBody>
            <TermsFields value={terms} onChange={setTerms} errors={errors.terms} />
          </CardBody>
        </Card>

        <Card>
          <CardHeader
            title="Layout"
            description="We'll prepare a room-by-room checklist for the move-in inspection. You can edit it later."
          />
          <CardBody>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3" role="radiogroup" aria-label="Layout">
              {LAYOUTS.map(([value, title, body]) => (
                <ChoiceCard key={value} selected={layout === value} onSelect={() => setLayout(value)} title={title} body={body} compact />
              ))}
            </div>
          </CardBody>
        </Card>

        {formError && <Alert tone="danger">{formError}</Alert>}
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <Link href="/app" className="inline-flex h-12 items-center justify-center px-6 text-ink-soft hover:text-ink">
            Cancel
          </Link>
          <Button type="submit" size="lg" loading={pending}>
            Create tenancy
          </Button>
        </div>
      </form>
    </div>
  );
}

function ChoiceCard({
  selected,
  onSelect,
  title,
  body,
  compact,
}: {
  selected: boolean;
  onSelect: () => void;
  title: string;
  body: string;
  compact?: boolean;
}) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={onSelect}
      className={cn(
        "rounded-xl border text-left transition-colors",
        compact ? "px-4 py-3" : "px-5 py-4",
        selected
          ? "border-sage-600 bg-sage-50 ring-1 ring-sage-600"
          : "border-line-strong bg-paper hover:border-ink-faint",
      )}
    >
      <span className={cn("block font-medium text-ink", !compact && "font-display text-lg font-normal")}>{title}</span>
      <span className="mt-0.5 block text-sm text-ink-soft">{body}</span>
    </button>
  );
}
