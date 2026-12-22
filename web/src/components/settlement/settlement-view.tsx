"use client";

import Link from "next/link";
import { useState, type FormEvent, type ReactNode } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Select, Textarea, fieldAria } from "@/components/ui/field";
import { apiUrl, errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDate, formatDateTime, formatPaise, paiseToRupeesInput, parseRupeesToPaise } from "@/lib/format";
import { CONDITION_LABEL } from "@/lib/inspection/types";
import { METHOD_LABEL, OFFLINE_METHODS, todayIso } from "@/lib/rent/labels";
import type { PaymentMethod } from "@/lib/rent/types";
import {
  CLAIM_STATUS,
  KIND_LABEL,
  STATUS_LABEL,
  resultLabel,
  type Claim,
  type ClaimKind,
  type PhotoRef,
  type Settlement,
} from "@/lib/settlement/types";

type Props = { tenancyId: string; settlement: Settlement; onChange: (next: Settlement) => void };

/** The Deposit tab: deductions with evidence, both sides' answers, the result and the refund. */
export function SettlementView({ tenancyId, settlement, onChange }: Props) {
  const base = `/api/v1/tenancies/${tenancyId}/settlement`;
  const act = useAction(onChange);

  if (!settlement.exists) {
    return (
      <Card className="max-w-2xl">
        <CardBody className="space-y-3 py-8">
          <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Deposit settlement</p>
          <h2 className="text-3xl text-ink">Settle the deposit with evidence, not arguments</h2>
          <p className="text-ink-soft">
            The landlord proposes any deductions, each linked to the move-out inspection or a repair, with photos from
            both move-in and move-out. Tenants accept or dispute each one. What&apos;s agreed is recorded in the shared
            books, and the rest of the deposit is refunded.
          </p>
          <Totals settlement={settlement} />
          {settlement.actions.start ? (
            <Button size="lg" loading={act.pending === "start"} onClick={() => void act.run("start", base, "POST")}>
              Start the deposit settlement
            </Button>
          ) : (
            <Alert tone="info">{settlement.blockedReason}</Alert>
          )}
          {act.error && <Alert tone="danger">{act.error}</Alert>}
        </CardBody>
      </Card>
    );
  }

  const status = settlement.status!;
  return (
    <div className="space-y-6">
      <Header base={base} settlement={settlement} />
      {settlement.blockedReason && <Alert tone="info">{settlement.blockedReason}</Alert>}
      <Totals settlement={settlement} />
      <NextStep base={base} tenancyId={tenancyId} settlement={settlement} onChange={onChange} />

      {(settlement.isLandlord || status !== "DRAFT") && (
        <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1.6fr)_minmax(0,1fr)]">
          <div className="space-y-6">
            <ClaimsCard base={base} settlement={settlement} onChange={onChange} />
          </div>
          <div className="space-y-6">
            {settlement.actions.addClaims && <AddClaimCard base={base} settlement={settlement} onChange={onChange} />}
            <HistoryCard settlement={settlement} />
          </div>
        </div>
      )}
    </div>
  );
}

// ---------------- shared ----------------

function useAction(onChange: (next: Settlement) => void) {
  const { api } = useAuth();
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  async function run(key: string, path: string, method: "POST" | "PUT" | "DELETE", json?: unknown): Promise<boolean> {
    setPending(key);
    setError(null);
    try {
      onChange(await api<Settlement>(path, { method, json }));
      return true;
    } catch (e) {
      setError(errorMessage(e));
      return false;
    } finally {
      setPending(null);
    }
  }
  return { pending, error, setError, run };
}

function Header({ base, settlement }: { base: string; settlement: Settlement }) {
  const { download } = useAuth();
  const [pending, setPending] = useState(false);
  const status = settlement.status!;
  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex items-center gap-3">
        <h2 className="text-2xl text-ink">Deposit settlement</h2>
        <Badge tone={status === "SETTLED" || status === "AGREED" ? "success" : status === "DRAFT" ? "neutral" : "warning"}>
          {STATUS_LABEL[status]}
        </Badge>
      </div>
      {(settlement.isLandlord || status !== "DRAFT") && (
        <Button
          variant="secondary"
          loading={pending}
          onClick={async () => {
            setPending(true);
            try {
              await download(`${base}/statement.pdf`, "rentora-deposit-settlement.pdf");
            } finally {
              setPending(false);
            }
          }}
        >
          Download statement (PDF)
        </Button>
      )}
    </div>
  );
}

function Totals({ settlement }: { settlement: Settlement }) {
  const t = settlement.totals;
  const rows: Array<[string, ReactNode, string?]> = [
    ["Deposit", formatPaise(t.depositPaise), t.depositPaidPaise < t.depositPaise ? `${formatPaise(t.depositPaidPaise)} actually paid` : undefined],
    [t.owedPaise >= 0 ? "Unpaid rent and charges" : "Paid in advance", `${t.owedPaise > 0 ? "−" : t.owedPaise < 0 ? "+" : ""}${formatPaise(Math.abs(t.owedPaise))}`],
    [t.frozen ? "Deductions agreed" : "Deductions claimed", `${t.deductionsPaise > 0 ? "−" : ""}${formatPaise(t.deductionsPaise)}`],
  ];
  return (
    <section aria-label="Settlement totals" className="grid grid-cols-1 gap-3 sm:grid-cols-[repeat(3,minmax(0,1fr))_minmax(0,1.3fr)]">
      {rows.map(([label, value, hint]) => (
        <div key={label} className="rounded-[var(--radius-card)] border border-line bg-paper px-4 py-3.5 shadow-[var(--shadow-card)]">
          <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">{label}</p>
          <p className="mt-1 font-serif text-2xl text-ink tabular-nums">{value}</p>
          {hint && <p className="mt-0.5 text-xs text-ink-soft">{hint}</p>}
        </div>
      ))}
      <div
        className={cn(
          "rounded-[var(--radius-card)] border px-4 py-3.5",
          t.netPaise >= 0 ? "border-sage-300/60 bg-sage-50" : "border-warning/30 bg-warning-soft",
        )}
      >
        <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">{t.frozen ? "Result" : "Result if agreed"}</p>
        <p className="mt-1 font-serif text-2xl text-ink tabular-nums">{resultLabel(t.netPaise, formatPaise)}</p>
        <p className="mt-0.5 text-xs text-ink-soft">Deposit − unpaid − deductions</p>
      </div>
    </section>
  );
}

// ---------------- next step (status-specific) ----------------

function NextStep({ base, tenancyId, settlement, onChange }: Props & { base: string }) {
  const act = useAction(onChange);
  const [reason, setReason] = useState("");
  const [method, setMethod] = useState<PaymentMethod>("UPI");
  const [paidOn, setPaidOn] = useState(todayIso());
  const [reference, setReference] = useState("");
  const [notReceived, setNotReceived] = useState(false);
  const { status, actions, isLandlord, totals } = settlement;
  const disputed = settlement.claims.filter((c) => c.status === "DISPUTED").length;

  let body: ReactNode = null;
  if (status === "DRAFT" && isLandlord) {
    body = (
      <>
        <p className="text-ink-soft">
          Add any deductions, linking each to the move-out inspection or a repair where you can. Tenants don&apos;t see
          this draft. Once sent, amounts can only be lowered, and they get 7 days to answer each one.
        </p>
        <Button loading={act.pending === "propose"} onClick={() => void act.run("propose", `${base}/propose`, "POST")}>
          {settlement.claims.length === 0 ? "Propose a full refund" : `Send ${settlement.claims.length} deduction${settlement.claims.length === 1 ? "" : "s"} to the tenants`}
        </Button>
      </>
    );
  } else if (status === "PROPOSED") {
    const due = settlement.responseDueAt ? formatDateTime(settlement.responseDueAt) : "";
    body = isLandlord ? (
      <>
        <p className="text-ink-soft">
          Tenants have until {due} to answer.{" "}
          {disputed > 0
            ? `${disputed} disputed: lower the amount (meeting their offer settles it) or withdraw.`
            : "After that, unanswered deductions can be treated as accepted."}
        </p>
        {actions.finalizeAfterDeadline && (
          <Button loading={act.pending === "finalize"} onClick={() => void act.run("finalize", `${base}/finalize`, "POST")}>
            Treat unanswered deductions as accepted
          </Button>
        )}
      </>
    ) : (
      <p className="text-ink-soft">
        Please accept or dispute each deduction below by {due}. If you dispute one, say why; you can also say what you would
        accept. Unanswered deductions are treated as accepted after that.
      </p>
    );
  } else if (status === "AGREED") {
    body = totals.netPaise > 0 ? (
      actions.recordRefund ? (
        <form
          className="space-y-3"
          noValidate
          onSubmit={(e: FormEvent) => {
            e.preventDefault();
            void act.run("refund", `${base}/refund`, "POST", { method, paidOn, reference: reference.trim() || null });
          }}
        >
          <p className="text-ink-soft">
            Pay {formatPaise(totals.netPaise)} back to the tenants, then record it here. It counts once they confirm it arrived.
          </p>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Field id="refund-method" label="How">
              <Select id="refund-method" value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                {OFFLINE_METHODS.map((m) => (
                  <option key={m} value={m}>
                    {METHOD_LABEL[m]}
                  </option>
                ))}
              </Select>
            </Field>
            <Field id="refund-date" label="Paid on">
              <Input id="refund-date" type="date" max={todayIso()} value={paidOn} onChange={(e) => setPaidOn(e.target.value)} />
            </Field>
            <Field id="refund-ref" label="Reference" optional>
              <Input id="refund-ref" maxLength={100} value={reference} onChange={(e) => setReference(e.target.value)} />
            </Field>
          </div>
          <Button type="submit" loading={act.pending === "refund"}>
            Record refund of {formatPaise(totals.netPaise)}
          </Button>
        </form>
      ) : (
        <p className="text-ink-soft">
          {settlement.refund?.status === "NOT_RECEIVED"
            ? "You reported the refund didn't arrive. Waiting for the landlord to pay it and record it again."
            : `Waiting for the landlord to refund ${formatPaise(totals.netPaise)}.`}
        </p>
      )
    ) : (
      <p className="text-ink-soft">
        After the deposit, the tenants still owe {formatPaise(-totals.netPaise)}.{" "}
        {isLandlord ? "It settles automatically once paid." : "Pay it from the "}
        {!isLandlord && (
          <Link href={`/app/tenancies/${tenancyId}/rent`} className="font-medium text-sage-700 underline">
            Rent tab
          </Link>
        )}
        {!isLandlord && "; the settlement completes once it's paid."}
      </p>
    );
  } else if (status === "REFUND_SENT" && settlement.refund) {
    const r = settlement.refund;
    const text = `${formatPaise(r.amountPaise)} by ${r.method === "UPI" ? "UPI" : METHOD_LABEL[r.method].toLowerCase()} on ${formatDate(r.paidOn)}${r.reference ? ` (ref ${r.reference})` : ""}`;
    body = actions.confirmRefund ? (
      <>
        <p className="text-ink-soft">The landlord says they refunded {text}. Has it reached you?</p>
        {!notReceived ? (
          <div className="flex flex-wrap gap-2">
            <Button loading={act.pending === "confirm"} onClick={() => void act.run("confirm", `${base}/refund/confirm`, "POST")}>
              Yes, I received it
            </Button>
            <Button variant="secondary" onClick={() => setNotReceived(true)}>
              Not received
            </Button>
          </div>
        ) : (
          <form
            className="space-y-2"
            onSubmit={(e: FormEvent) => {
              e.preventDefault();
              if (!reason.trim()) return act.setError("Say what you checked.");
              void act.run("not-received", `${base}/refund/not-received`, "POST", { note: reason.trim() });
            }}
          >
            <label htmlFor="not-received" className="sr-only">
              What you checked
            </label>
            <Input
              id="not-received"
              autoFocus
              placeholder="e.g. Nothing in my bank account as of today"
              value={reason}
              onChange={(e) => setReason(e.target.value)}
            />
            <div className="flex gap-2">
              <Button type="submit" variant="danger" loading={act.pending === "not-received"}>
                Report not received
              </Button>
              <Button variant="ghost" onClick={() => setNotReceived(false)}>
                Back
              </Button>
            </div>
          </form>
        )}
      </>
    ) : (
      <p className="text-ink-soft">You recorded a refund of {text}. Waiting for the tenants to confirm it arrived.</p>
    );
  } else if (status === "SETTLED") {
    body = (
      <p className="text-ink-soft">
        The deposit is settled and the tenancy has ended. The statement and everything else stay here for both of you.
        {settlement.recordHash && (
          <span className="mt-1 block font-mono text-xs break-all text-ink-faint">Fingerprint {settlement.recordHash}</span>
        )}
      </p>
    );
  }
  if (!body) return null;
  return (
    <Card>
      <CardBody className="space-y-3">
        {body}
        {act.error && <Alert tone="danger">{act.error}</Alert>}
      </CardBody>
    </Card>
  );
}

// ---------------- claims ----------------

function ClaimsCard({ base, settlement, onChange }: Omit<Props, "tenancyId"> & { base: string }) {
  return (
    <Card>
      <CardHeader
        title="Deductions"
        description={
          settlement.status === "DRAFT"
            ? "Only you can see these until you send them."
            : "Each with its evidence and both sides' positions. Nothing here is ever deleted."
        }
      />
      <ul className="divide-y divide-line">
        {settlement.claims.map((claim) => (
          <ClaimRow key={claim.id} base={base} claim={claim} onChange={onChange} />
        ))}
        {settlement.claims.length === 0 && (
          <li className="px-6 py-6 text-ink-soft">No deductions. The whole deposit is due back, less any unpaid rent.</li>
        )}
      </ul>
    </Card>
  );
}

function ClaimRow({ base, claim, onChange }: { base: string; claim: Claim; onChange: (next: Settlement) => void }) {
  const act = useAction(onChange);
  const [mode, setMode] = useState<"dispute" | "revise" | "withdraw" | null>(null);
  const [reason, setReason] = useState("");
  const [amount, setAmount] = useState("");
  const status = CLAIM_STATUS[claim.status];
  const path = `${base}/claims/${claim.id}`;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (mode === "dispute") {
      if (!reason.trim()) return act.setError("Say why you dispute this deduction.");
      const counter = amount.trim() ? parseRupeesToPaise(amount) : null;
      if (amount.trim() && counter === null) return act.setError("Enter what you'd accept in rupees, or leave it empty.");
      if (await act.run("dispute", `${path}/respond`, "POST", { decision: "DISPUTE", reason: reason.trim(), counterPaise: counter })) setMode(null);
    } else if (mode === "revise") {
      const paise = parseRupeesToPaise(amount);
      if (paise === null || paise < 100) return act.setError("Enter the new, lower amount.");
      if (await act.run("revise", `${path}/revise`, "POST", { amountPaise: paise, note: reason.trim() || null })) setMode(null);
    } else if (mode === "withdraw") {
      if (await act.run("withdraw", `${path}/withdraw`, "POST", { note: reason.trim() || null })) setMode(null);
    }
  }

  return (
    <li className="px-6 py-5">
      <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
        <div className="min-w-0">
          <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">{KIND_LABEL[claim.kind]}</p>
          <p className="mt-0.5 font-medium text-ink">{claim.description}</p>
        </div>
        <div className="flex items-center gap-2">
          <span className={cn("text-lg font-medium tabular-nums", claim.status === "WITHDRAWN" ? "text-ink-faint line-through" : "text-ink")}>
            {formatPaise(claim.amountPaise)}
          </span>
          <Badge tone={status.tone}>{status.label}</Badge>
        </div>
      </div>
      {claim.amountPaise < claim.originalPaise && (
        <p className="mt-1 text-sm text-ink-faint">Originally {formatPaise(claim.originalPaise)}</p>
      )}
      {claim.item && <ItemEvidenceView evidence={claim.item} />}
      {claim.repair && (
        <p className="mt-2 text-sm text-ink-soft">
          Repair #{claim.repair.number} {claim.repair.title}
          {claim.repair.costPaise != null && (
            <>
              {" "}· cost {formatPaise(claim.repair.costPaise)}
              {claim.repair.costBorneBy && <>, paid by {claim.repair.costBorneBy.toLowerCase()}</>}
            </>
          )}
        </p>
      )}
      {claim.status === "DISPUTED" && (
        <div className="mt-3 rounded-lg bg-danger-soft/60 px-3.5 py-2.5 text-sm">
          <span className="font-medium text-ink">{claim.respondedByName}:</span> <span className="text-ink">&ldquo;{claim.responseReason}&rdquo;</span>
          {claim.counterPaise != null && <span className="text-ink-soft"> Would accept {formatPaise(claim.counterPaise)}.</span>}
        </div>
      )}

      {mode === null && (claim.actions.respond || claim.actions.revise || claim.actions.withdraw || claim.actions.edit) && (
        <div className="mt-3 flex flex-wrap gap-2">
          {claim.actions.respond && (
            <>
              <Button size="sm" loading={act.pending === "accept"} onClick={() => void act.run("accept", `${path}/respond`, "POST", { decision: "ACCEPT" })}>
                Accept
              </Button>
              <Button size="sm" variant="secondary" onClick={() => setMode("dispute")}>
                Dispute
              </Button>
            </>
          )}
          {claim.actions.revise && (
            <Button
              size="sm"
              variant="secondary"
              onClick={() => {
                setAmount(claim.counterPaise != null ? paiseToRupeesInput(claim.counterPaise) : "");
                setMode("revise");
              }}
            >
              {claim.counterPaise != null ? "Lower the amount" : "Revise"}
            </Button>
          )}
          {claim.actions.withdraw && (
            <Button size="sm" variant="ghost" onClick={() => setMode("withdraw")}>
              Withdraw
            </Button>
          )}
          {claim.actions.edit && (
            <Button size="sm" variant="ghost" loading={act.pending === "delete"} onClick={() => void act.run("delete", path, "DELETE")}>
              Remove
            </Button>
          )}
        </div>
      )}
      {mode && (
        <form onSubmit={submit} className="mt-3 space-y-2" noValidate>
          {mode !== "withdraw" && (
            <Field
              id={`amount-${claim.id}`}
              label={mode === "dispute" ? "What you'd accept (₹)" : "New amount (₹)"}
              optional={mode === "dispute"}
              hint={mode === "revise" && claim.counterPaise != null ? `Meeting their offer of ${formatPaise(claim.counterPaise)} settles it.` : undefined}
            >
              <Input id={`amount-${claim.id}`} inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
          )}
          <Field id={`reason-${claim.id}`} label={mode === "dispute" ? "Why you dispute it" : "Note"} optional={mode !== "dispute"}>
            <Textarea id={`reason-${claim.id}`} rows={2} maxLength={1000} value={reason} onChange={(e) => setReason(e.target.value)} />
          </Field>
          <div className="flex gap-2">
            <Button type="submit" size="sm" variant={mode === "withdraw" ? "danger" : "primary"} loading={act.pending === mode}>
              {mode === "dispute" ? "Send dispute" : mode === "revise" ? "Lower amount" : "Withdraw deduction"}
            </Button>
            <Button size="sm" variant="ghost" onClick={() => { setMode(null); act.setError(null); }}>
              Cancel
            </Button>
          </div>
        </form>
      )}
      {act.error && <Alert tone="danger" className="mt-3">{act.error}</Alert>}
    </li>
  );
}

function ItemEvidenceView({ evidence }: { evidence: NonNullable<Claim["item"]> }) {
  return (
    <div className="mt-3 rounded-lg bg-parchment/70 px-3.5 py-3 text-sm">
      <p className="text-ink-soft">
        <span className="font-medium text-ink">{evidence.name}</span> · {evidence.roomName}
      </p>
      <div className="mt-2 grid grid-cols-2 gap-3">
        <Side label="Move-in" condition={evidence.before ? CONDITION_LABEL[evidence.before] : "Not recorded"} note={evidence.beforeNote} photos={evidence.beforePhotos} />
        <Side label="Move-out" condition={CONDITION_LABEL[evidence.after]} note={evidence.afterNote} photos={evidence.afterPhotos} highlight={evidence.change === "WORSE"} />
      </div>
    </div>
  );
}

function Side({ label, condition, note, photos, highlight }: { label: string; condition: string; note: string | null; photos: PhotoRef[]; highlight?: boolean }) {
  return (
    <div>
      <p className="text-xs text-ink-faint">{label}</p>
      <p className={cn("font-medium", highlight ? "text-danger" : "text-ink")}>{condition}</p>
      {note && <p className="text-xs text-ink-soft">{note}</p>}
      {photos.length > 0 && (
        <div className="mt-1.5 flex flex-wrap gap-1.5">
          {photos.slice(0, 3).map((p) => (
            <a key={p.id} href={apiUrl(p.url)} target="_blank" rel="noreferrer" className="block size-14 overflow-hidden rounded-md border border-line bg-paper">
              {/* eslint-disable-next-line @next/next/no-img-element -- signed, short-lived API URLs */}
              <img src={apiUrl(p.url)} alt={`${label} photo`} loading="lazy" className="size-full object-cover" />
            </a>
          ))}
        </div>
      )}
    </div>
  );
}

// ---------------- adding a deduction (draft) ----------------

function AddClaimCard({ base, settlement, onChange }: Omit<Props, "tenancyId"> & { base: string }) {
  const act = useAction(onChange);
  const [kind, setKind] = useState<ClaimKind>("DAMAGE");
  const [description, setDescription] = useState("");
  const [amount, setAmount] = useState("");
  const [itemId, setItemId] = useState("");
  const [repairId, setRepairId] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});

  function applySuggestion(s: Settlement["suggestions"][number]) {
    setKind(s.after === "MISSING" ? "MISSING_ITEM" : "DAMAGE");
    setItemId(s.itemId);
    setDescription(`${s.name} (${s.roomName}): ${s.before ? CONDITION_LABEL[s.before].toLowerCase() : "?"} at move-in, ${CONDITION_LABEL[s.after].toLowerCase()} at move-out`);
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const paise = parseRupeesToPaise(amount);
    const next: Record<string, string> = {};
    if (!description.trim()) next.description = "Describe what the deduction is for.";
    if (paise === null || paise < 100) next.amount = "Enter an amount of at least ₹1.";
    setErrors(next);
    if (Object.keys(next).length) return;
    const ok = await act.run("add", `${base}/claims`, "POST", {
      kind,
      description: description.trim(),
      amountPaise: paise,
      inspectionItemId: itemId || null,
      repairTicketId: repairId || null,
    });
    if (ok) {
      setDescription("");
      setAmount("");
      setItemId("");
      setRepairId("");
    }
  }

  return (
    <Card>
      <CardHeader title="Add a deduction" description="Link evidence where you can; it's shown to the tenants beside the amount." />
      <CardBody className="space-y-4">
        {settlement.suggestions.length > 0 && (
          <div>
            <p className="text-sm font-medium text-ink">Worse than at move-in</p>
            <ul className="mt-2 space-y-1.5">
              {settlement.suggestions.map((s) => (
                <li key={s.itemId} className="flex items-center justify-between gap-3 text-sm">
                  <span className="text-ink-soft">
                    {s.name} · {s.roomName}: {s.before ? CONDITION_LABEL[s.before] : "?"} → <span className="text-danger">{CONDITION_LABEL[s.after]}</span>
                  </span>
                  <Button size="sm" variant="ghost" onClick={() => applySuggestion(s)}>
                    Use
                  </Button>
                </li>
              ))}
            </ul>
          </div>
        )}
        <form onSubmit={submit} className="space-y-3" noValidate>
          <div className="grid grid-cols-2 gap-3">
            <Field id="claim-kind" label="Type">
              <Select id="claim-kind" value={kind} onChange={(e) => setKind(e.target.value as ClaimKind)}>
                {(Object.keys(KIND_LABEL) as ClaimKind[]).map((k) => (
                  <option key={k} value={k}>
                    {KIND_LABEL[k]}
                  </option>
                ))}
              </Select>
            </Field>
            <Field id="claim-amount" label="Amount (₹)" error={errors.amount}>
              <Input {...fieldAria("claim-amount", errors.amount)} inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
          </div>
          <Field id="claim-description" label="What it's for" error={errors.description}>
            <Textarea {...fieldAria("claim-description", errors.description)} rows={2} maxLength={1000} value={description} onChange={(e) => setDescription(e.target.value)} />
          </Field>
          {itemId && (
            <p className="text-sm text-ink-soft">
              Linked to a move-out item.{" "}
              <button type="button" className="text-sage-700 underline" onClick={() => setItemId("")}>
                Unlink
              </button>
            </p>
          )}
          {settlement.repairs.length > 0 && (
            <Field id="claim-repair" label="Related repair" optional>
              <Select id="claim-repair" value={repairId} onChange={(e) => setRepairId(e.target.value)}>
                <option value="">None</option>
                {settlement.repairs.map((r) => (
                  <option key={r.ticketId} value={r.ticketId}>
                    #{r.number} {r.title}
                    {r.costPaise != null ? ` (${formatPaise(r.costPaise)})` : ""}
                  </option>
                ))}
              </Select>
            </Field>
          )}
          {act.error && <Alert tone="danger">{act.error}</Alert>}
          <Button type="submit" loading={act.pending === "add"}>
            Add deduction
          </Button>
        </form>
      </CardBody>
    </Card>
  );
}

function HistoryCard({ settlement }: { settlement: Settlement }) {
  if (settlement.events.length === 0) return null;
  return (
    <Card>
      <CardBody>
        <h3 className="font-display text-xl text-ink">History</h3>
        <ol className="mt-3 space-y-3">
          {settlement.events.map((e, i) => (
            <li key={i} className="text-sm">
              <p className="text-ink-faint">
                {formatDateTime(e.createdAt)} · {e.actorName}
              </p>
              <p className="text-ink">
                {e.kind.toLowerCase().replaceAll("_", " ").replace(/^\w/, (c) => c.toUpperCase())}
                {e.message && <span className="text-ink-soft">: {e.message}</span>}
              </p>
            </li>
          ))}
        </ol>
      </CardBody>
    </Card>
  );
}
