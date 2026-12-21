"use client";

import { useState, type FormEvent } from "react";
import { Avatar } from "@/components/layout/app-shell";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Select, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate } from "@/lib/format";
import { ROLE_LABEL } from "@/lib/tenancy/labels";
import type { CreatedInvite, TenancyRole } from "@/lib/tenancy/types";

export function PeopleCard() {
  const { tenancy, reload } = useTenancy();
  const { api } = useAuth();
  const [created, setCreated] = useState<CreatedInvite | null>(null);
  const hasLandlord = tenancy.members.some((m) => m.role === "LANDLORD");

  async function revoke(inviteId: string) {
    await api(`/api/v1/tenancies/${tenancy.id}/invites/${inviteId}`, { method: "DELETE" }).catch(() => undefined);
    await reload();
  }

  return (
    <Card>
      <CardHeader title="People" description="Everyone here sees the same record." />
      <CardBody className="space-y-6">
        <ul className="divide-y divide-line">
          {tenancy.members.map((m) => (
            <li key={m.userId} className="flex items-center gap-3 py-3 first:pt-0">
              <Avatar name={m.displayName} className="size-10 text-sm" />
              <div className="min-w-0 flex-1">
                <p className="truncate font-medium text-ink">
                  {m.displayName}
                  {m.isMe && <span className="font-normal text-ink-faint"> (you)</span>}
                </p>
                <p className="truncate text-sm text-ink-soft">
                  {ROLE_LABEL[m.role]}
                  {m.email && <> · {m.email}</>}
                </p>
              </div>
              {tenancy.status !== "CANCELLED" &&
                (m.confirmedCurrentVersion ? (
                  <Badge tone="success">Confirmed</Badge>
                ) : (
                  <Badge tone="warning">Not confirmed</Badge>
                ))}
            </li>
          ))}
        </ul>

        {tenancy.pendingInvites.length > 0 && (
          <div>
            <h3 className="text-sm font-medium text-ink">Pending invites</h3>
            <ul className="mt-2 space-y-2">
              {tenancy.pendingInvites.map((invite) => (
                <li key={invite.id} className="flex items-center justify-between gap-3 rounded-lg bg-parchment px-3.5 py-2.5 text-sm">
                  <span className="min-w-0 truncate text-ink-soft">
                    {ROLE_LABEL[invite.role]} · {invite.email ?? "anyone with the link"} · expires {formatDate(invite.expiresAt)}
                  </span>
                  {tenancy.editable && (
                    <Button variant="ghost" size="sm" onClick={() => void revoke(invite.id)}>
                      Revoke
                    </Button>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}

        {created && <InviteLink invite={created} onDone={() => setCreated(null)} />}
        {tenancy.editable && !created && (
          <InviteForm
            defaultRole={hasLandlord ? "TENANT" : tenancy.myRole === "TENANT" ? "LANDLORD" : "TENANT"}
            canInviteLandlord={!hasLandlord}
            onCreated={async (invite) => {
              setCreated(invite);
              await reload();
            }}
          />
        )}
      </CardBody>
    </Card>
  );
}

function InviteForm({
  defaultRole,
  canInviteLandlord,
  onCreated,
}: {
  defaultRole: TenancyRole;
  canInviteLandlord: boolean;
  onCreated: (invite: CreatedInvite) => void;
}) {
  const { tenancy } = useTenancy();
  const { api } = useAuth();
  const [role, setRole] = useState<TenancyRole>(defaultRole);
  const [email, setEmail] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const trimmed = email.trim();
    if (trimmed && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setError("Enter a valid email, or leave it empty to share a link.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      onCreated(
        await api<CreatedInvite>(`/api/v1/tenancies/${tenancy.id}/invites`, {
          method: "POST",
          json: { role, email: trimmed || null },
        }),
      );
      setEmail("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <form onSubmit={submit} noValidate className="space-y-4 rounded-xl border border-line bg-ivory/60 p-5">
      <div>
        <h3 className="font-display text-lg text-ink">Invite someone</h3>
        <p className="text-sm text-ink-soft">
          Add their email to send it and make sure only they can use it, or leave it empty to share a link yourself.
        </p>
      </div>
      <div className="grid gap-4 sm:grid-cols-[10rem_minmax(0,1fr)]">
        <Field id="invite-role" label="As">
          <Select {...fieldAria("invite-role")} value={role} onChange={(e) => setRole(e.target.value as TenancyRole)}>
            {canInviteLandlord && <option value="LANDLORD">Landlord</option>}
            <option value="TENANT">Tenant</option>
          </Select>
        </Field>
        <Field id="invite-email" label="Their email" optional error={error}>
          <Input
            {...fieldAria("invite-email", error)}
            type="email"
            placeholder="name@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
          />
        </Field>
      </div>
      <div className="flex justify-end">
        <Button type="submit" loading={pending}>
          {email.trim() ? "Send invite" : "Create invite link"}
        </Button>
      </div>
    </form>
  );
}

function InviteLink({ invite, onDone }: { invite: CreatedInvite; onDone: () => void }) {
  const { tenancy } = useTenancy();
  const [copied, setCopied] = useState(false);
  const link = `${window.location.origin}/invite/${invite.token}`;
  const message = `Join our tenancy for ${tenancy.property.nickname} on Rentora as the ${ROLE_LABEL[invite.role].toLowerCase()}: ${link}`;

  return (
    <div className="space-y-4 rounded-xl border border-sage-300 bg-sage-50 p-5">
      <div>
        <h3 className="font-display text-lg text-sage-900">Invite ready</h3>
        <p className="text-sm text-sage-900/80">
          {invite.emailed
            ? `We emailed it to ${invite.email}. You can also share the link directly.`
            : invite.email
              ? `We couldn't send the email right now. Share the link directly; it only works for ${invite.email}.`
              : "Anyone with this link can join once, so send it only to the right person."}{" "}
          It expires on {formatDate(invite.expiresAt)}, and this is the only time the link is shown.
        </p>
      </div>
      <div className="flex gap-2">
        <Input readOnly value={link} aria-label="Invite link" onFocus={(e) => e.currentTarget.select()} className="font-mono text-sm" />
        <Button
          variant="secondary"
          onClick={async () => {
            await navigator.clipboard.writeText(link);
            setCopied(true);
          }}
        >
          {copied ? "Copied" : "Copy"}
        </Button>
      </div>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <a
          href={`https://wa.me/?text=${encodeURIComponent(message)}`}
          target="_blank"
          rel="noopener noreferrer"
          className="text-sm font-medium text-sage-700 underline-offset-4 hover:underline"
        >
          Share on WhatsApp →
        </a>
        <Button variant="ghost" size="sm" onClick={onDone}>
          Done
        </Button>
      </div>
      {!invite.emailed && invite.email && <Alert tone="warning">Email delivery failed; the invite itself is valid.</Alert>}
    </div>
  );
}
