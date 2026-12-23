"use client";

import { ScrollRegion } from "@/components/ui/scroll-region";
import { useState, type FormEvent, type ReactNode } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Select, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDate, formatPaise, paiseToRupeesInput, parseRupeesToPaise } from "@/lib/format";
import {
  ACCOUNT_LABEL,
  CHARGE_STATUS,
  METHOD_LABEL,
  OFFLINE_METHODS,
  PAYMENT_STATUS,
  suggestedAmount,
  todayIso,
} from "@/lib/rent/labels";
import { CheckoutCancelled, openRazorpayCheckout } from "@/lib/rent/razorpay";
import type { Account, CheckoutResult, CheckoutView, Payment, PaymentMethod, RentOverview } from "@/lib/rent/types";

type RentProps = {
  rent: RentOverview;
  setRent: (rent: RentOverview) => void;
};

type Props = RentProps & { tenancyId: string };

/** The Rent tab: what's owed, paying, payments with receipts, the statement and the ledger check. */
export function RentView({ tenancyId, rent, setRent }: Props) {
  const [notice, setNotice] = useState<{ text: string; paymentId?: string } | null>(null);
  const base = `/api/v1/tenancies/${tenancyId}/rent`;

  if (!rent.active && !rent.ended) {
    return (
      <Card className="max-w-2xl">
        <CardBody className="py-8">
          <h2 className="text-2xl text-ink">Rent starts once the tenancy is active</h2>
          <p className="mt-2 text-ink-soft">
            When everyone has confirmed the tenancy details, Rentora works out each month&apos;s rent and the deposit
            from the agreed terms, and keeps a shared statement both sides can trust.
          </p>
        </CardBody>
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      <Summary rent={rent} />
      {rent.ended && (
        <Alert tone="info" title="This tenancy has ended">
          The deposit has been settled. The statement below is the final record.
        </Alert>
      )}
      {rent.endsOn && !rent.ended && (
        <p className="text-sm text-ink-soft">
          The tenancy ends on <span className="font-medium text-ink">{formatDate(rent.endsOn)}</span>. Rent is charged up to
          and including that day; a part month is charged by the day.
        </p>
      )}
      {notice && (
        <Alert tone="success" title={notice.text}>
          {notice.paymentId && <ReceiptButton base={base} paymentId={notice.paymentId} variant="link" />}
        </Alert>
      )}
      <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-[minmax(0,1.5fr)_minmax(0,1fr)]">
        <div className="space-y-6">
          {rent.permissions.canPayOnline && (
            <PayCard base={base} rent={rent} setRent={setRent} onPaid={(text, paymentId) => setNotice({ text, paymentId })} />
          )}
          <ChargesCard rent={rent} />
          <PaymentsCard base={base} rent={rent} setRent={setRent} />
          <StatementCard rent={rent} />
        </div>
        <div className="space-y-6">
          {rent.permissions.canRecordPayment && (
            <RecordPaymentCard base={base} rent={rent} setRent={setRent} onDone={(text) => setNotice({ text })} />
          )}
          <LedgerCard rent={rent} />
        </div>
      </div>
    </div>
  );
}

// ---------------- summary ----------------

function Summary({ rent }: { rent: RentOverview }) {
  const { totals, nextDue } = rent;
  const overdue = rent.charges.some((c) => c.status === "OVERDUE");
  return (
    <section aria-label="Rent summary" className="grid grid-cols-2 gap-3 lg:grid-cols-4">
      <Stat
        label="Due now"
        value={formatPaise(totals.dueNowPaise)}
        tone={totals.dueNowPaise > 0 ? (overdue ? "danger" : "warning") : "success"}
        hint={totals.dueNowPaise > 0 ? (overdue ? "Includes overdue charges" : "Due today") : "All caught up"}
      />
      <Stat
        label={nextDue?.status === "OVERDUE" ? "Oldest unpaid" : "Next due"}
        value={nextDue ? formatPaise(nextDue.remainingPaise) : "—"}
        hint={nextDue ? `${nextDue.label} · ${formatDate(nextDue.dueDate)}` : "Nothing scheduled"}
      />
      <Stat
        label="Deposit held"
        value={formatPaise(totals.depositHeldPaise)}
        hint={`of ${formatPaise(totals.depositPaise)} agreed`}
      />
      <Stat
        label="Paid to date"
        value={formatPaise(totals.paidToDatePaise)}
        hint={totals.advancePaise > 0 ? `${formatPaise(totals.advancePaise)} in advance` : `Rent ${formatPaise(totals.monthlyRentPaise)}/month`}
      />
    </section>
  );
}

function Stat({ label, value, hint, tone }: { label: string; value: string; hint: string; tone?: "success" | "warning" | "danger" }) {
  return (
    <div className="rounded-[var(--radius-card)] border border-line bg-paper px-4 py-4 shadow-[var(--shadow-card)] sm:px-5">
      <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">{label}</p>
      <p
        className={cn(
          "mt-1.5 font-serif text-2xl text-ink tabular-nums sm:text-3xl",
          tone === "danger" && "text-danger",
          tone === "warning" && "text-warning",
        )}
      >
        {value}
      </p>
      <p className="mt-1 truncate text-sm text-ink-soft" title={hint}>
        {hint}
      </p>
    </div>
  );
}

// ---------------- paying online ----------------

function PayCard({
  base,
  rent,
  setRent,
  onPaid,
}: RentProps & { base: string; onPaid: (text: string, paymentId: string) => void }) {
  const { api } = useAuth();
  const [amount, setAmount] = useState(() => paiseToRupeesInput(suggestedAmount(rent)));
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const [simulated, setSimulated] = useState<CheckoutView | null>(null);
  const max = rent.totals.payablePaise;

  async function finish(order: CheckoutView, result: CheckoutResult) {
    const next = await api<RentOverview>(`${base}/payments/${order.paymentId}/checkout`, { method: "POST", json: result });
    setRent(next);
    onPaid(`Payment of ${formatPaise(order.amountPaise)} received. Thank you!`, order.paymentId);
  }

  async function start(event: FormEvent) {
    event.preventDefault();
    const paise = parseRupeesToPaise(amount);
    if (paise === null || paise < 100) return setError("Enter an amount of at least ₹1.");
    if (paise > max) return setError(`You can pay at most ${formatPaise(max)} right now.`);
    setPending(true);
    setError(null);
    try {
      const order = await api<CheckoutView>(`${base}/orders`, { method: "POST", json: { amountPaise: paise } });
      if (order.gateway === "SIMULATED") {
        setSimulated(order);
        return;
      }
      await finish(order, await openRazorpayCheckout(order));
    } catch (e) {
      setError(e instanceof CheckoutCancelled ? e.message : errorMessage(e));
      // A failed attempt shows up in the payments list.
      api<RentOverview>(base).then(setRent, () => undefined);
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title="Pay rent online"
        description="UPI, cards and netbanking through Razorpay. Your receipt is issued the moment the payment clears."
      />
      <CardBody>
        <form onSubmit={start} className="flex flex-col gap-3 sm:flex-row sm:items-end" noValidate>
          <Field
            id="pay-amount"
            label="Amount (₹)"
            error={error}
            hint={`Up to ${formatPaise(max)}, including the next charge.`}
            className="flex-1"
          >
            <Input
              {...fieldAria("pay-amount", error, true)}
              inputMode="decimal"
              value={amount}
              onChange={(e) => setAmount(e.target.value)}
            />
          </Field>
          <Button type="submit" size="lg" loading={pending} className="sm:mb-[26px]">
            Pay {(() => {
              const paise = parseRupeesToPaise(amount);
              return paise ? formatPaise(paise) : "";
            })()}
          </Button>
        </form>
      </CardBody>
      {simulated && (
        <SimulatedCheckout
          order={simulated}
          onClose={() => setSimulated(null)}
          onResult={async (result) => {
            setSimulated(null);
            setPending(true);
            setError(null);
            try {
              if (result.ok) {
                await finish(simulated, result.value);
              } else {
                setError(result.error);
                setRent(await api<RentOverview>(base));
              }
            } catch (e) {
              setError(errorMessage(e));
            } finally {
              setPending(false);
            }
          }}
        />
      )}
    </Card>
  );
}

type SimulatedResult = { ok: true; value: CheckoutResult } | { ok: false; error: string };

/**
 * Stand-in for Razorpay's window when the server runs the simulated gateway (local development and demos).
 * The server signs the result exactly as Razorpay would, so the real verification runs afterwards.
 */
function SimulatedCheckout({
  order,
  onClose,
  onResult,
}: {
  order: CheckoutView;
  onClose: () => void;
  onResult: (result: SimulatedResult) => void;
}) {
  const { api } = useAuth();
  const [pending, setPending] = useState<"pay" | "fail" | null>(null);

  async function attempt(succeed: boolean) {
    setPending(succeed ? "pay" : "fail");
    try {
      const response = await api<{ succeeded: boolean; gatewayOrderId: string; gatewayPaymentId: string; signature: string; error: string | null }>(
        `/api/v1/payments/simulator/${order.orderId}`,
        { method: "POST", json: { succeed } },
      );
      onResult(
        response.succeeded
          ? { ok: true, value: { gatewayOrderId: response.gatewayOrderId, gatewayPaymentId: response.gatewayPaymentId, signature: response.signature } }
          : { ok: false, error: response.error ?? "The payment failed." },
      );
    } catch (e) {
      onResult({ ok: false, error: errorMessage(e) });
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-end justify-center bg-ink/40 p-4 sm:items-center" role="presentation">
      <div role="dialog" aria-modal="true" aria-labelledby="sim-title" className="w-full max-w-sm rounded-2xl bg-paper p-6 shadow-xl">
        <p className="text-xs font-medium tracking-wide text-warning uppercase">Test mode · no real money</p>
        <h2 id="sim-title" className="mt-2 text-2xl text-ink">
          {formatPaise(order.amountPaise)}
        </h2>
        <p className="mt-1 text-sm text-ink-soft">
          {order.description}. This server uses a simulated payment gateway; choose what the bank does.
        </p>
        <div className="mt-6 flex flex-col gap-2">
          <Button size="lg" loading={pending === "pay"} disabled={pending !== null} onClick={() => void attempt(true)}>
            Pay {formatPaise(order.amountPaise)}
          </Button>
          <Button variant="secondary" loading={pending === "fail"} disabled={pending !== null} onClick={() => void attempt(false)}>
            Simulate a declined payment
          </Button>
          <Button variant="ghost" disabled={pending !== null} onClick={onClose}>
            Cancel
          </Button>
        </div>
      </div>
    </div>
  );
}

// ---------------- charges ----------------

function ChargesCard({ rent }: { rent: RentOverview }) {
  return (
    <Card>
      <CardHeader title="Charges" description="Worked out from the agreed terms. Payments clear the oldest charge first." />
      <ul className="divide-y divide-line">
        {rent.charges.map((charge) => {
          const status = CHARGE_STATUS[charge.status];
          return (
            <li key={charge.id} className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 px-6 py-3.5">
              <div className="min-w-0">
                <p className="font-medium text-ink">{charge.label}</p>
                <p className="text-sm text-ink-faint">Due {formatDate(charge.dueDate)}</p>
              </div>
              <div className="flex items-center gap-3">
                <div className="text-right">
                  <p className="text-ink tabular-nums">{formatPaise(charge.amountPaise)}</p>
                  {charge.status !== "PAID" && charge.paidPaise > 0 && (
                    <p className="text-xs text-ink-faint tabular-nums">{formatPaise(charge.remainingPaise)} left</p>
                  )}
                </div>
                <Badge tone={status.tone}>{status.label}</Badge>
              </div>
            </li>
          );
        })}
        {rent.charges.length === 0 && <li className="px-6 py-5 text-ink-faint">No charges yet.</li>}
      </ul>
    </Card>
  );
}

// ---------------- payments ----------------

function PaymentsCard({ base, rent, setRent }: RentProps & { base: string }) {
  return (
    <Card>
      <CardHeader title="Payments" description="Every payment, with its receipt. Nothing is ever deleted." />
      <ul className="divide-y divide-line">
        {rent.payments.map((payment) => (
          <PaymentRow key={payment.id} base={base} payment={payment} setRent={setRent} />
        ))}
        {rent.payments.length === 0 && <li className="px-6 py-5 text-ink-faint">No payments yet.</li>}
      </ul>
    </Card>
  );
}

function PaymentRow({ base, payment, setRent }: { base: string; payment: Payment; setRent: (rent: RentOverview) => void }) {
  const { api } = useAuth();
  const [mode, setMode] = useState<"reject" | "void" | null>(null);
  const [reason, setReason] = useState("");
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const status = PAYMENT_STATUS[payment.status];
  const when = payment.paidOn ? formatDate(payment.paidOn) : formatDate(payment.createdAt);

  async function act(action: "confirm" | "reject" | "void", event?: FormEvent) {
    event?.preventDefault();
    if (action !== "confirm" && !reason.trim()) return setError("Add a short reason; it stays on the record.");
    setPending(action);
    setError(null);
    try {
      setRent(await api<RentOverview>(`${base}/payments/${payment.id}/${action}`, {
        method: "POST",
        json: action === "confirm" ? {} : { reason: reason.trim() },
      }));
      setMode(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  return (
    <li className="px-6 py-4">
      <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
        <div className="min-w-0">
          <p className={cn("font-medium text-ink tabular-nums", payment.status === "VOIDED" && "line-through decoration-ink-faint")}>
            {formatPaise(payment.amountPaise)}
            <span className="ml-2 font-normal text-ink-soft">· {METHOD_LABEL[payment.method]}</span>
          </p>
          <p className="text-sm text-ink-faint">
            {when} · {payment.payerName}
            {payment.recordedByName !== payment.payerName && <> · recorded by {payment.recordedByName}</>}
            {payment.reference && <> · ref {payment.reference}</>}
            {payment.receiptNumber && <> · {payment.receiptNumber}</>}
          </p>
          {payment.failureReason && <p className="mt-1 text-sm text-danger">{payment.failureReason}</p>}
          {payment.decisionReason && (
            <p className="mt-1 text-sm text-ink-soft">
              {payment.status === "VOIDED" ? "Voided" : "Rejected"}: {payment.decisionReason}
            </p>
          )}
          {payment.note && <p className="mt-1 text-sm text-ink-soft">&ldquo;{payment.note}&rdquo;</p>}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Badge tone={status.tone}>{status.label}</Badge>
          {payment.receiptNumber && <ReceiptButton base={base} paymentId={payment.id} />}
        </div>
      </div>

      {(payment.canConfirm || payment.canVoid) && mode === null && (
        <div className="mt-3 flex flex-wrap gap-2">
          {payment.canConfirm && (
            <>
              <Button size="sm" loading={pending === "confirm"} onClick={() => void act("confirm")}>
                I received this
              </Button>
              <Button size="sm" variant="secondary" onClick={() => setMode("reject")}>
                Reject
              </Button>
            </>
          )}
          {payment.canVoid && (
            <Button size="sm" variant="ghost" onClick={() => setMode("void")}>
              Void…
            </Button>
          )}
        </div>
      )}
      {mode && (
        <form onSubmit={(e) => void act(mode, e)} className="mt-3 flex flex-col gap-2 sm:flex-row sm:items-start">
          <div className="flex-1">
            <label htmlFor={`reason-${payment.id}`} className="sr-only">
              Reason
            </label>
            <Input
              id={`reason-${payment.id}`}
              autoFocus
              maxLength={300}
              placeholder={mode === "reject" ? "Why? e.g. Not received in my account" : "Why? e.g. Entered twice"}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
            />
          </div>
          <div className="flex gap-2">
            <Button type="submit" variant="danger" loading={pending === mode}>
              {mode === "reject" ? "Reject payment" : "Void payment"}
            </Button>
            <Button variant="ghost" onClick={() => setMode(null)}>
              Cancel
            </Button>
          </div>
        </form>
      )}
      {error && <Alert tone="danger" className="mt-3">{error}</Alert>}
    </li>
  );
}

function ReceiptButton({ base, paymentId, variant = "button" }: { base: string; paymentId: string; variant?: "button" | "link" }) {
  const { download } = useAuth();
  const [pending, setPending] = useState(false);
  const [failed, setFailed] = useState(false);
  async function save() {
    setPending(true);
    setFailed(false);
    try {
      await download(`${base}/payments/${paymentId}/receipt.pdf`, "rentora-receipt.pdf");
    } catch {
      setFailed(true);
    } finally {
      setPending(false);
    }
  }
  if (variant === "link") {
    return (
      <button type="button" onClick={() => void save()} className="font-medium text-sage-700 underline underline-offset-2 hover:text-sage-900">
        {pending ? "Preparing…" : failed ? "Download failed, try again" : "Download receipt (PDF)"}
      </button>
    );
  }
  return (
    <Button size="sm" variant="secondary" loading={pending} onClick={() => void save()}>
      {failed ? "Retry receipt" : "Receipt"}
    </Button>
  );
}

// ---------------- recording an offline payment ----------------

function RecordPaymentCard({ base, rent, setRent, onDone }: RentProps & { base: string; onDone: (text: string) => void }) {
  const { api } = useAuth();
  const landlord = rent.permissions.isLandlord;
  const [open, setOpen] = useState(false);
  const [amount, setAmount] = useState("");
  const [method, setMethod] = useState<PaymentMethod>("UPI");
  const [paidOn, setPaidOn] = useState(todayIso());
  const [payerId, setPayerId] = useState(rent.tenants.length === 1 ? rent.tenants[0].userId : "");
  const [reference, setReference] = useState("");
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const paise = parseRupeesToPaise(amount);
    const next: Record<string, string> = {};
    if (paise === null || paise < 100) next.amount = "Enter an amount of at least ₹1.";
    if (!paidOn) next.paidOn = "Pick the date it was paid.";
    else if (paidOn > todayIso()) next.paidOn = "The date can't be in the future.";
    if (landlord && !payerId) next.payer = "Choose who paid.";
    setErrors(next);
    if (Object.keys(next).length) return;
    setPending(true);
    setError(null);
    try {
      setRent(await api<RentOverview>(`${base}/payments`, {
        method: "POST",
        json: { amountPaise: paise, method, paidOn, payerId: landlord ? payerId : null, reference: reference.trim() || null },
      }));
      onDone(
        landlord
          ? `Recorded ${formatPaise(paise!)}. A receipt has been issued.`
          : `Reported ${formatPaise(paise!)}. It will count once your landlord confirms it.`,
      );
      setOpen(false);
      setAmount("");
      setReference("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title={landlord ? "Record a payment" : "Paid outside Rentora?"}
        description={
          landlord
            ? "Cash, UPI or bank transfer you received directly. It counts at once and a receipt is issued."
            : "Report a payment you made directly to your landlord. It counts once they confirm it."
        }
      />
      <CardBody>
        {!open ? (
          <Button variant="secondary" onClick={() => setOpen(true)}>
            {landlord ? "Record a payment" : "Report a payment"}
          </Button>
        ) : (
          <form onSubmit={submit} className="space-y-4" noValidate>
            <Field id="offline-amount" label="Amount (₹)" error={errors.amount}>
              <Input {...fieldAria("offline-amount", errors.amount)} inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
            <div className="grid grid-cols-2 gap-3">
              <Field id="offline-method" label="How">
                <Select id="offline-method" value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                  {OFFLINE_METHODS.map((m) => (
                    <option key={m} value={m}>
                      {METHOD_LABEL[m]}
                    </option>
                  ))}
                </Select>
              </Field>
              <Field id="offline-date" label="Paid on" error={errors.paidOn}>
                <Input {...fieldAria("offline-date", errors.paidOn)} type="date" max={todayIso()} value={paidOn} onChange={(e) => setPaidOn(e.target.value)} />
              </Field>
            </div>
            {landlord && rent.tenants.length > 1 && (
              <Field id="offline-payer" label="Paid by" error={errors.payer}>
                <Select {...fieldAria("offline-payer", errors.payer)} value={payerId} onChange={(e) => setPayerId(e.target.value)}>
                  <option value="">Choose a tenant</option>
                  {rent.tenants.map((t) => (
                    <option key={t.userId} value={t.userId}>
                      {t.name}
                    </option>
                  ))}
                </Select>
              </Field>
            )}
            <Field id="offline-ref" label="Reference" optional hint="UPI transaction ID, cheque number…">
              <Input {...fieldAria("offline-ref", null, true)} maxLength={100} value={reference} onChange={(e) => setReference(e.target.value)} />
            </Field>
            {error && <Alert tone="danger">{error}</Alert>}
            <div className="flex gap-2">
              <Button type="submit" loading={pending}>
                {landlord ? "Record payment" : "Report payment"}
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

// ---------------- statement and ledger ----------------

function StatementCard({ rent }: { rent: RentOverview }) {
  return (
    <Card>
      <CardHeader title="Statement" description="Every charge and payment in date order, with the running balance." />
      <ScrollRegion label="Statement">
        <table className="w-full min-w-[34rem] text-sm">
          <thead>
            <tr className="border-b border-line bg-parchment/60 text-left text-xs tracking-wide text-ink-faint uppercase">
              <th scope="col" className="px-6 py-2.5 font-medium">Date</th>
              <th scope="col" className="py-2.5 font-medium">Description</th>
              <th scope="col" className="py-2.5 text-right font-medium">Charged</th>
              <th scope="col" className="py-2.5 pl-4 text-right font-medium">Paid</th>
              <th scope="col" className="px-6 py-2.5 text-right font-medium">Balance</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-line">
            {rent.statement.map((row, i) => (
              <tr key={i}>
                <td className="px-6 py-2.5 whitespace-nowrap text-ink-soft">{formatDate(row.date)}</td>
                <td className="py-2.5 pr-3 text-ink">{row.description}</td>
                <td className="py-2.5 text-right text-ink tabular-nums">{row.chargedPaise ? formatPaise(row.chargedPaise) : ""}</td>
                <td className="py-2.5 pl-4 text-right text-sage-700 tabular-nums">{row.paidPaise ? formatPaise(row.paidPaise) : ""}</td>
                <td className="px-6 py-2.5 text-right font-medium text-ink tabular-nums">{balanceLabel(row.balancePaise)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {rent.statement.length === 0 && <p className="px-6 py-5 text-ink-faint">Nothing yet.</p>}
      </ScrollRegion>
    </Card>
  );
}

function balanceLabel(paise: number): ReactNode {
  return paise < 0 ? <>{formatPaise(-paise)} <span className="font-normal text-ink-faint">advance</span></> : formatPaise(paise);
}

function LedgerCard({ rent }: { rent: RentOverview }) {
  const { ledger } = rent;
  const accounts = Object.entries(ledger.balances) as [Account, number][];
  return (
    <Card>
      <CardHeader
        title="Books"
        description="Every amount is recorded twice (double-entry), so the books must always balance. Entries can't be edited."
      />
      <CardBody className="space-y-4">
        <div className={cn("flex items-center gap-2.5 rounded-lg px-3.5 py-2.5 text-sm", ledger.balanced ? "bg-sage-50 text-sage-900" : "bg-danger-soft text-danger")}>
          <span aria-hidden="true" className="text-base">{ledger.balanced ? "✓" : "!"}</span>
          <span>
            {ledger.balanced ? "Balanced" : "Out of balance"} · {ledger.entries} {ledger.entries === 1 ? "entry" : "entries"} · debits{" "}
            {formatPaise(ledger.totalDebitsPaise)} = credits {formatPaise(ledger.totalCreditsPaise)}
          </span>
        </div>
        {accounts.length > 0 && (
          <dl className="space-y-2 text-sm">
            {accounts.map(([account, balance]) => (
              <div key={account} className="flex justify-between gap-4">
                <dt className="text-ink-soft">{ACCOUNT_LABEL[account] ?? account}</dt>
                <dd className="text-ink tabular-nums">{formatPaise(Math.abs(balance))}</dd>
              </div>
            ))}
          </dl>
        )}
      </CardBody>
    </Card>
  );
}
