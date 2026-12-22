"use client";

import Link from "next/link";
import { useRef, useState, type FormEvent } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody } from "@/components/ui/card";
import { Field, Input, Select, Textarea } from "@/components/ui/field";
import { apiUrl, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime, formatPaise, parseRupeesToPaise } from "@/lib/format";
import { compressPhoto } from "@/lib/inspection/compress";
import {
  CATEGORY_LABEL,
  STATUS,
  URGENCY,
  eventText,
  type CostBorneBy,
  type RepairEvent,
  type RepairPhoto,
  type TicketDetail,
} from "@/lib/repair/types";

type Props = { tenancyId: string; ticket: TicketDetail; onChange: (next: TicketDetail) => void };

type Mode = "acknowledge" | "start" | "resolve" | "close" | "reopen" | "cancel" | null;

/** One repair ticket: what's wrong, what can be done next, and its full history. */
export function TicketView({ tenancyId, ticket, onChange }: Props) {
  const { summary, actions } = ticket;
  const status = STATUS[summary.status];
  const [viewing, setViewing] = useState<RepairPhoto | null>(null);
  const base = `/api/v1/tenancies/${tenancyId}/repairs/${summary.id}`;

  return (
    <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
      <div className="space-y-6">
        <Card>
          <CardBody className="space-y-3">
            <Link href={`/app/tenancies/${tenancyId}/repairs`} className="text-sm text-ink-soft hover:text-ink">
              ← All repairs
            </Link>
            <div className="flex flex-wrap items-start justify-between gap-3">
              <h2 className="text-3xl text-ink">
                <span className="text-ink-faint">#{summary.number}</span> {summary.title}
              </h2>
              <div className="flex flex-wrap gap-2">
                {summary.urgency === "URGENT" && <Badge tone="danger">Urgent</Badge>}
                <Badge tone={status.tone}>{status.label}</Badge>
              </div>
            </div>
            <p className="text-sm text-ink-faint">
              {CATEGORY_LABEL[summary.category]}
              {summary.roomName && <> · {summary.roomName}</>} · reported by {summary.raisedByName},{" "}
              {formatDateTime(summary.raisedAt)}
            </p>
            <p className="whitespace-pre-line text-ink">{ticket.description}</p>
            {summary.overdue && (
              <Alert tone="danger">
                No response yet. {URGENCY[summary.urgency].label} repairs should be acknowledged by{" "}
                {formatDateTime(summary.responseDueAt)}.
              </Alert>
            )}
            {ticket.costPaise != null && (
              <p className="text-sm text-ink-soft">
                Repair cost {formatPaise(ticket.costPaise)}
                {ticket.costBorneBy && <>, paid by {ticket.costBorneBy.toLowerCase()}</>}.
              </p>
            )}
          </CardBody>
        </Card>

        <Card>
          <CardBody>
            <h3 className="font-display text-xl text-ink">History</h3>
            <ol className="mt-4 space-y-5">
              {ticket.events.map((event) => (
                <TimelineEntry key={event.id} event={event} onOpenPhoto={setViewing} />
              ))}
            </ol>
          </CardBody>
          {actions.comment && <Composer base={base} onChange={onChange} />}
        </Card>
      </div>

      <ActionsCard base={base} ticket={ticket} onChange={onChange} />

      {viewing && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink/80 p-4" role="dialog" aria-modal="true" aria-label="Photo">
          <div className="max-h-full max-w-3xl">
            {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
            <img src={apiUrl(viewing.url)} alt="" className="max-h-[75vh] rounded-lg object-contain" />
            <div className="mt-3 flex flex-wrap items-center justify-between gap-3 text-sm text-paper/90">
              <span>
                {viewing.uploadedByName}, {formatDateTime(viewing.receivedAt)} · SHA-256 {viewing.sha256.slice(0, 16)}…
              </span>
              <Button size="sm" variant="secondary" onClick={() => setViewing(null)}>
                Close
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function TimelineEntry({ event, onOpenPhoto }: { event: RepairEvent; onOpenPhoto: (photo: RepairPhoto) => void }) {
  const important = ["RESOLVED", "REOPENED", "CLOSED", "AUTO_CLOSED", "CANCELLED"].includes(event.kind);
  return (
    <li className="relative pl-6">
      <span
        aria-hidden="true"
        className={cn(
          "absolute top-1.5 left-0 size-2.5 rounded-full",
          event.kind === "REOPENED" ? "bg-danger" : important ? "bg-sage-600" : "bg-line-strong",
        )}
      />
      <p className="text-sm">
        <span className="font-medium text-ink">{event.actorName}</span>{" "}
        <span className="text-ink-soft">{eventText(event.kind)}</span>
        <span className="text-ink-faint"> · {formatDateTime(event.createdAt)}</span>
      </p>
      {event.message && <p className="mt-1 whitespace-pre-line text-ink">{event.message}</p>}
      {event.photos.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-2">
          {event.photos.map((photo) => (
            <button
              key={photo.id}
              type="button"
              onClick={() => onOpenPhoto(photo)}
              className="block size-24 overflow-hidden rounded-lg border border-line bg-parchment"
              aria-label={`Open photo added ${formatDateTime(photo.receivedAt)}`}
            >
              {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
              <img src={apiUrl(photo.url)} alt="" loading="lazy" className="size-full object-cover" />
            </button>
          ))}
        </div>
      )}
    </li>
  );
}

function Composer({ base, onChange }: { base: string; onChange: (next: TicketDetail) => void }) {
  const { api } = useAuth();
  const [message, setMessage] = useState("");
  const [pending, setPending] = useState<"comment" | "photo" | null>(null);
  const [error, setError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  async function comment(event: FormEvent) {
    event.preventDefault();
    if (!message.trim()) return;
    setPending("comment");
    setError(null);
    try {
      onChange(await api<TicketDetail>(`${base}/comments`, { method: "POST", json: { message: message.trim() } }));
      setMessage("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  async function upload(files: FileList | null) {
    if (!files?.length) return;
    setPending("photo");
    setError(null);
    try {
      for (const file of Array.from(files)) {
        const blob = await compressPhoto(file);
        const form = new FormData();
        form.append("file", blob, file.name.replace(/\.\w+$/, "") + (blob.type === "image/jpeg" ? ".jpg" : ""));
        onChange(await api<TicketDetail>(`${base}/photos`, { method: "POST", form }));
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
      if (fileInput.current) fileInput.current.value = "";
    }
  }

  return (
    <form onSubmit={comment} className="border-t border-line px-6 py-4">
      <label htmlFor="repair-comment" className="sr-only">
        Add a comment
      </label>
      <Textarea
        id="repair-comment"
        rows={2}
        maxLength={2000}
        placeholder="Add a comment"
        value={message}
        onChange={(e) => setMessage(e.target.value)}
      />
      <div className="mt-3 flex flex-wrap items-center gap-2">
        <Button type="submit" size="sm" loading={pending === "comment"} disabled={!message.trim()}>
          Comment
        </Button>
        <Button size="sm" variant="secondary" loading={pending === "photo"} onClick={() => fileInput.current?.click()}>
          Add photos
        </Button>
        <input
          ref={fileInput}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          capture="environment"
          multiple
          className="hidden"
          aria-label="Add photos"
          onChange={(e) => void upload(e.target.files)}
        />
      </div>
      {error && <Alert tone="danger" className="mt-3">{error}</Alert>}
    </form>
  );
}

function ActionsCard({ base, ticket, onChange }: { base: string; ticket: TicketDetail; onChange: (next: TicketDetail) => void }) {
  const { api } = useAuth();
  const { actions, summary } = ticket;
  const [mode, setMode] = useState<Mode>(null);
  const [message, setMessage] = useState("");
  const [cost, setCost] = useState("");
  const [borneBy, setBorneBy] = useState<CostBorneBy>("LANDLORD");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const any = Object.entries(actions).some(([k, v]) => k !== "comment" && v);

  const copy: Record<Exclude<Mode, null>, { button: string; title: string; placeholder: string; required?: boolean; variant?: "danger" }> = {
    acknowledge: { button: "Acknowledge", title: "Let them know you've seen it", placeholder: "e.g. Plumber will come on Saturday morning" },
    start: { button: "Start work", title: "Work has started", placeholder: "Optional note" },
    resolve: { button: "Mark as fixed", title: "Mark as fixed", placeholder: "What was done?" },
    close: { button: "Yes, it's fixed", title: "Confirm the fix", placeholder: "Optional note" },
    reopen: { button: "Not fixed", title: "It's not fixed", placeholder: "What's still wrong? (required)", required: true, variant: "danger" },
    cancel: { button: "Cancel ticket", title: "Cancel this ticket", placeholder: "Why? (optional)", variant: "danger" },
  };

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!mode) return;
    if (copy[mode].required && !message.trim()) return setError("Please add a short explanation.");
    let json: Record<string, unknown> = { message: message.trim() || null };
    if (mode === "resolve" && cost.trim()) {
      const paise = parseRupeesToPaise(cost);
      if (paise === null) return setError("Enter the cost in rupees, or leave it empty.");
      json = { ...json, costPaise: paise, costBorneBy: borneBy };
    }
    setPending(true);
    setError(null);
    try {
      onChange(await api<TicketDetail>(`${base}/${mode}`, { method: "POST", json }));
      setMode(null);
      setMessage("");
      setCost("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card className="lg:sticky lg:top-24">
      <CardBody className="space-y-4">
        <h3 className="font-display text-xl text-ink">Next step</h3>
        {!any && (
          <p className="text-sm text-ink-soft">
            {summary.status === "RESOLVED"
              ? "Marked as fixed. Waiting for a tenant to confirm; it closes automatically after a week."
              : summary.status === "CLOSED" || summary.status === "CANCELLED"
                ? "This ticket is finished. Its history stays here for both of you."
                : "Waiting for the landlord. You'll get an email when something changes."}
          </p>
        )}
        {mode === null ? (
          <div className="flex flex-wrap gap-2">
            {actions.acknowledge && <Button onClick={() => setMode("acknowledge")}>Acknowledge</Button>}
            {actions.start && (
              <Button variant={actions.acknowledge ? "secondary" : "primary"} onClick={() => setMode("start")}>
                Start work
              </Button>
            )}
            {actions.resolve && (
              <Button variant={actions.acknowledge || actions.start ? "secondary" : "primary"} onClick={() => setMode("resolve")}>
                Mark as fixed
              </Button>
            )}
            {actions.close && <Button onClick={() => setMode("close")}>Yes, it&apos;s fixed</Button>}
            {actions.reopen && (
              <Button variant="secondary" onClick={() => setMode("reopen")}>
                Not fixed
              </Button>
            )}
            {actions.cancel && (
              <Button variant="ghost" onClick={() => setMode("cancel")}>
                Cancel ticket
              </Button>
            )}
          </div>
        ) : (
          <form onSubmit={submit} className="space-y-3" noValidate>
            <p className="font-medium text-ink">{copy[mode].title}</p>
            <label htmlFor="action-message" className="sr-only">
              Message
            </label>
            <Textarea
              id="action-message"
              rows={3}
              maxLength={2000}
              placeholder={copy[mode].placeholder}
              value={message}
              onChange={(e) => setMessage(e.target.value)}
              autoFocus
            />
            {mode === "resolve" && (
              <div className="grid grid-cols-2 gap-3">
                <Field id="repair-cost" label="Cost (₹)" optional>
                  <Input id="repair-cost" inputMode="decimal" value={cost} onChange={(e) => setCost(e.target.value)} />
                </Field>
                <Field id="repair-borne" label="Paid by">
                  <Select id="repair-borne" value={borneBy} onChange={(e) => setBorneBy(e.target.value as CostBorneBy)}>
                    <option value="LANDLORD">Landlord</option>
                    <option value="TENANT">Tenant</option>
                    <option value="SHARED">Shared</option>
                  </Select>
                </Field>
              </div>
            )}
            {error && <Alert tone="danger">{error}</Alert>}
            <div className="flex gap-2">
              <Button type="submit" variant={copy[mode].variant ?? "primary"} loading={pending}>
                {copy[mode].button}
              </Button>
              <Button variant="ghost" onClick={() => { setMode(null); setError(null); }}>
                Back
              </Button>
            </div>
          </form>
        )}
        <p className="border-t border-line pt-3 text-xs text-ink-faint">
          {URGENCY[summary.urgency].label} · {URGENCY[summary.urgency].hint}
        </p>
      </CardBody>
    </Card>
  );
}
