"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Select, Textarea, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime } from "@/lib/format";
import {
  CATEGORY_LABEL,
  STATUS,
  URGENCY,
  type RepairCategory,
  type RepairUrgency,
  type TicketDetail,
  type TicketList,
} from "@/lib/repair/types";

/** The Repairs tab: counts, the raise form and every ticket, open ones first. */
export function RepairList({ tenancyId, list }: { tenancyId: string; list: TicketList }) {
  const [raising, setRaising] = useState(false);
  const base = `/app/tenancies/${tenancyId}/repairs`;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <dl className="flex flex-wrap gap-x-8 gap-y-2">
          <Count label="With the landlord" value={list.open} />
          <Count label="Past response time" value={list.overdue} danger />
          <Count label="Fixed, awaiting confirmation" value={list.awaitingConfirmation} />
        </dl>
        {list.canRaise && !raising && (
          <Button size="lg" onClick={() => setRaising(true)}>
            Report a repair
          </Button>
        )}
      </div>

      {raising && <RaiseForm tenancyId={tenancyId} rooms={list.rooms} onCancel={() => setRaising(false)} />}
      {!list.canRaise && <Alert tone="info">Repairs can be reported once the tenancy is active.</Alert>}

      <Card>
        <ul className="divide-y divide-line">
          {list.tickets.map((t) => {
            const status = STATUS[t.status];
            return (
              <li key={t.id}>
                <Link
                  href={`${base}/${t.id}`}
                  className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2 px-6 py-4 transition-colors hover:bg-parchment/60"
                >
                  <div className="min-w-0">
                    <p className="font-medium text-ink">
                      <span className="text-ink-faint">#{t.number}</span> {t.title}
                    </p>
                    <p className="text-sm text-ink-faint">
                      {CATEGORY_LABEL[t.category]}
                      {t.roomName && <> · {t.roomName}</>} · {t.raisedByName}, {formatDateTime(t.raisedAt)}
                      {t.comments > 0 && <> · {t.comments} {t.comments === 1 ? "comment" : "comments"}</>}
                      {t.photos > 0 && <> · {t.photos} {t.photos === 1 ? "photo" : "photos"}</>}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    {t.urgency === "URGENT" && t.status !== "CLOSED" && t.status !== "CANCELLED" && <Badge tone="danger">Urgent</Badge>}
                    {t.overdue && <Badge tone="danger">No response yet</Badge>}
                    <Badge tone={status.tone}>{status.label}</Badge>
                  </div>
                </Link>
              </li>
            );
          })}
          {list.tickets.length === 0 && (
            <li className="px-6 py-10 text-center">
              <p className="font-display text-xl text-ink">No repairs reported</p>
              <p className="mt-1 text-sm text-ink-soft">
                Report anything that needs fixing here, with photos. Both of you see the same history, which helps at move-out.
              </p>
            </li>
          )}
        </ul>
      </Card>
    </div>
  );
}

function Count({ label, value, danger }: { label: string; value: number; danger?: boolean }) {
  return (
    <div>
      <dt className="text-xs font-medium tracking-wide text-ink-faint uppercase">{label}</dt>
      <dd className={cn("font-display text-3xl tabular-nums", danger && value > 0 ? "text-danger" : "text-ink")}>{value}</dd>
    </div>
  );
}

function RaiseForm({ tenancyId, rooms, onCancel }: { tenancyId: string; rooms: string[]; onCancel: () => void }) {
  const { api } = useAuth();
  const router = useRouter();
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [category, setCategory] = useState<RepairCategory>("PLUMBING");
  const [urgency, setUrgency] = useState<RepairUrgency>("NORMAL");
  const [room, setRoom] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!title.trim()) next.title = "Give it a short title, e.g. “Bathroom tap leaking”.";
    if (!description.trim()) next.description = "Describe the problem: where, what happens, since when.";
    setErrors(next);
    if (Object.keys(next).length) return;
    setPending(true);
    setError(null);
    try {
      const ticket = await api<TicketDetail>(`/api/v1/tenancies/${tenancyId}/repairs`, {
        method: "POST",
        json: { title: title.trim(), description: description.trim(), category, urgency, roomName: room || null },
      });
      router.push(`/app/tenancies/${tenancyId}/repairs/${ticket.summary.id}`);
    } catch (e) {
      setError(errorMessage(e));
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader title="Report a repair" description="You can add photos on the next screen." />
      <CardBody>
        <form onSubmit={submit} className="space-y-4" noValidate>
          <Field id="repair-title" label="What needs fixing?" error={errors.title}>
            <Input {...fieldAria("repair-title", errors.title)} maxLength={120} value={title} onChange={(e) => setTitle(e.target.value)} />
          </Field>
          <Field id="repair-description" label="Details" error={errors.description}>
            <Textarea
              {...fieldAria("repair-description", errors.description)}
              rows={4}
              maxLength={2000}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
            />
          </Field>
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <Field id="repair-category" label="Type">
              <Select id="repair-category" value={category} onChange={(e) => setCategory(e.target.value as RepairCategory)}>
                {(Object.keys(CATEGORY_LABEL) as RepairCategory[]).map((c) => (
                  <option key={c} value={c}>
                    {CATEGORY_LABEL[c]}
                  </option>
                ))}
              </Select>
            </Field>
            <Field id="repair-room" label="Room" optional>
              <Select id="repair-room" value={room} onChange={(e) => setRoom(e.target.value)}>
                <option value="">Not specific to a room</option>
                {rooms.map((r) => (
                  <option key={r} value={r}>
                    {r}
                  </option>
                ))}
              </Select>
            </Field>
          </div>
          <fieldset>
            <legend className="text-sm font-medium text-ink">How urgent?</legend>
            <div className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-3">
              {(Object.keys(URGENCY) as RepairUrgency[]).map((u) => (
                <label
                  key={u}
                  className={cn(
                    "cursor-pointer rounded-lg border px-3.5 py-3 text-sm transition-colors",
                    urgency === u ? "border-sage-600 bg-sage-50" : "border-line bg-paper hover:border-line-strong",
                  )}
                >
                  <input type="radio" name="urgency" value={u} checked={urgency === u} onChange={() => setUrgency(u)} className="sr-only" />
                  <span className="font-medium text-ink">{URGENCY[u].label}</span>
                  <span className="mt-0.5 block text-xs text-ink-soft">{URGENCY[u].hint}</span>
                </label>
              ))}
            </div>
          </fieldset>
          {error && <Alert tone="danger">{error}</Alert>}
          <div className="flex gap-2">
            <Button type="submit" loading={pending}>
              Report repair
            </Button>
            <Button variant="ghost" onClick={onCancel}>
              Cancel
            </Button>
          </div>
        </form>
      </CardBody>
    </Card>
  );
}
