"use client";

import { useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Textarea, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate, formatDateTime } from "@/lib/format";
import type { MoveOutOverview } from "@/lib/moveout/types";

type Props = { tenancyId: string; overview: MoveOutOverview; onChange: (next: MoveOutOverview) => void };

/** Give or withdraw notice; shows the notice in force and when the tenancy ends. */
export function NoticeCard({ tenancyId, overview, onChange }: Props) {
  const { api } = useAuth();
  const [open, setOpen] = useState(false);
  const [date, setDate] = useState(overview.earliestMoveOutDate);
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState<"give" | "withdraw" | null>(null);
  const [confirmWithdraw, setConfirmWithdraw] = useState(false);
  const base = `/api/v1/tenancies/${tenancyId}`;
  const { notice } = overview;

  async function give(event: FormEvent) {
    event.preventDefault();
    if (!date) return setError("Pick the last day of the tenancy.");
    if (date < overview.earliestMoveOutDate) {
      return setError(`With ${overview.noticePeriodDays} days' notice, the earliest date is ${formatDate(overview.earliestMoveOutDate)}.`);
    }
    setPending("give");
    setError(null);
    try {
      onChange(await api<MoveOutOverview>(`${base}/notice`, { method: "POST", json: { moveOutDate: date, note: note.trim() || null } }));
      setOpen(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  async function withdraw() {
    setPending("withdraw");
    setError(null);
    try {
      onChange(await api<MoveOutOverview>(`${base}/notice/withdraw`, { method: "POST" }));
      setConfirmWithdraw(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  if (notice) {
    return (
      <Card>
        <CardBody className="space-y-3">
          <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Notice given</p>
          <p className="font-serif text-3xl text-ink">Last day: {formatDate(notice.moveOutDate)}</p>
          <p className="text-sm text-ink-soft">
            Given by {notice.givenByName} on {formatDateTime(notice.givenAt)}. Rent is charged up to and including this day.
          </p>
          {notice.note && <p className="text-sm text-ink-soft">&ldquo;{notice.note}&rdquo;</p>}
          {notice.canWithdraw &&
            (confirmWithdraw ? (
              <div className="flex flex-wrap items-center gap-2 pt-1">
                <span className="text-sm text-ink-soft">Withdraw your notice? The tenancy continues as agreed.</span>
                <Button size="sm" variant="danger" loading={pending === "withdraw"} onClick={() => void withdraw()}>
                  Yes, withdraw
                </Button>
                <Button size="sm" variant="ghost" onClick={() => setConfirmWithdraw(false)}>
                  Keep it
                </Button>
              </div>
            ) : (
              <Button size="sm" variant="secondary" onClick={() => setConfirmWithdraw(true)}>
                Withdraw notice
              </Button>
            ))}
          {error && <Alert tone="danger">{error}</Alert>}
        </CardBody>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader
        title="Notice to vacate"
        description={
          overview.agreedEndDate
            ? `The agreement ends on ${formatDate(overview.agreedEndDate)}. Either of you can give notice to end it earlier (${overview.noticePeriodDays} days' notice).`
            : `Open-ended tenancy. Either of you can end it with ${overview.noticePeriodDays} days' notice.`
        }
      />
      <CardBody>
        {!overview.canGiveNotice ? (
          <p className="text-sm text-ink-soft">Notice can be given once the tenancy is active.</p>
        ) : !open ? (
          <Button variant="secondary" onClick={() => setOpen(true)}>
            Give notice
          </Button>
        ) : (
          <form onSubmit={give} className="space-y-4" noValidate>
            <Field id="notice-date" label="Last day of the tenancy" error={error} hint={`Earliest: ${formatDate(overview.earliestMoveOutDate)}`}>
              <Input
                {...fieldAria("notice-date", error, true)}
                type="date"
                min={overview.earliestMoveOutDate}
                max={overview.agreedEndDate ?? undefined}
                value={date}
                onChange={(e) => setDate(e.target.value)}
              />
            </Field>
            <Field id="notice-note" label="Note" optional>
              <Textarea id="notice-note" rows={2} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
            </Field>
            <p className="text-sm text-ink-soft">
              Everyone in the tenancy is emailed. Rent is adjusted to end on this day, and the move-out inspection opens two
              weeks before it.
            </p>
            <div className="flex gap-2">
              <Button type="submit" loading={pending === "give"}>
                Give notice
              </Button>
              <Button variant="ghost" onClick={() => setOpen(false)}>
                Cancel
              </Button>
            </div>
          </form>
        )}
      </CardBody>
    </Card>
  );
}
