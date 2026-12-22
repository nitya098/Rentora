"use client";

import { useRef, useState, type FormEvent } from "react";
import { useTenancy } from "@/components/tenancy/tenancy-context";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Select, Textarea, fieldAria } from "@/components/ui/field";
import { Spinner } from "@/components/ui/spinner";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDateTime } from "@/lib/format";
import { compressPhoto } from "@/lib/inspection/compress";
import { comparisonOf, inspectionLabel, type InspectionDetail, type InspectionItem, type Photo, type Verification } from "@/lib/inspection/types";
import { ROLE_LABEL } from "@/lib/tenancy/labels";
import { ComparisonCard } from "./baseline";
import { PhotoViewer } from "./item-card";
import { RecordView } from "./record-view";

type Props = {
  detail: InspectionDetail;
  update: (fn: (d: InspectionDetail) => InspectionDetail) => void;
};

/** Everything after the walkthrough: review and sign, wait for signatures, or the locked record. */
export function AfterCompletion({ detail, update }: Props) {
  const [viewing, setViewing] = useState<{ photo: Photo; item: InspectionItem } | null>(null);
  const open = (photo: Photo, item: InspectionItem) => setViewing({ photo, item });
  const comparison = comparisonOf(detail);
  return (
    <>
      {comparison && (
        <div className="mb-6">
          <ComparisonCard comparison={comparison} />
        </div>
      )}
      {detail.summary.status === "LOCKED" ? (
        <LockedView detail={detail} update={update} onOpenPhoto={open} />
      ) : detail.review.iAmReviewer ? (
        <ReviewView detail={detail} update={update} onOpenPhoto={open} />
      ) : (
        <AwaitingView detail={detail} update={update} onOpenPhoto={open} />
      )}
      {viewing && <PhotoViewer photo={viewing.photo} item={viewing.item} onClose={() => setViewing(null)} />}
    </>
  );
}

type ViewProps = Props & { onOpenPhoto: (photo: Photo, item: InspectionItem) => void };

function useInspectionActions(detail: InspectionDetail, update: Props["update"]) {
  const { tenancy } = useTenancy();
  const { api, download } = useAuth();
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const base = `/api/v1/tenancies/${tenancy.id}/inspections/${detail.summary.id}`;

  async function run(name: string, path: string, json?: unknown) {
    setPending(name);
    setError(null);
    try {
      const next = await api<InspectionDetail>(`${base}${path}`, { method: json === undefined ? "POST" : "PUT", json });
      update(() => next);
      return true;
    } catch (e) {
      setError(errorMessage(e));
      return false;
    } finally {
      setPending(null);
    }
  }

  async function pdf() {
    setPending("pdf");
    setError(null);
    try {
      await download(`${base}/report.pdf`, `rentora-${inspectionLabel(detail.summary.type)}-report.pdf`);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(null);
    }
  }

  return { base, pending, error, setError, run, pdf };
}

// ---------------- reviewer ----------------

function ReviewView({ detail, update, onOpenPhoto }: ViewProps) {
  const { base, pending, error, run, pdf } = useInspectionActions(detail, update);
  const { summary, review } = detail;
  const total = summary.totalItems;
  const reviewed = total - review.itemsAwaitingMyReview;
  const percent = total ? Math.round((reviewed / total) * 100) : 0;

  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-warning/25 bg-warning-soft px-5 py-4">
        <p className="font-medium text-warning">Your review is needed</p>
        <p className="mt-1 text-sm text-ink-soft">
          {summary.completedByName} completed the {inspectionLabel(summary.type)} inspection. Go through each item and accept
          it, or dispute it with a reason and your own photos. Disputes stay on the record permanently, which protects you
          later.
          {summary.reviewDeadline && (
            <>
              {" "}
              Please sign by <span className="font-medium text-ink">{formatDateTime(summary.reviewDeadline)}</span>; after
              that the report can be locked showing &ldquo;no response&rdquo; from you.
            </>
          )}
        </p>
      </div>

      <div className="sticky top-16 z-10 -mx-5 border-b border-line bg-ivory/95 px-5 py-3 backdrop-blur sm:mx-0 sm:rounded-xl sm:border">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p className="text-sm text-ink">
            <span className="font-medium">{reviewed}</span> of {total} reviewed
            {review.disputedItems > 0 && <> · {review.disputedItems} disputed</>}
          </p>
          <div className="flex gap-2">
            {review.itemsAwaitingMyReview > 0 && (
              <Button
                variant="secondary"
                size="sm"
                loading={pending === "accept"}
                onClick={() => void run("accept", "/review/accept-remaining")}
              >
                Accept {review.itemsAwaitingMyReview} remaining
              </Button>
            )}
            <Button
              size="sm"
              loading={pending === "sign"}
              disabled={review.itemsAwaitingMyReview > 0}
              onClick={() => void run("sign", "/sign")}
            >
              Sign inspection
            </Button>
          </div>
        </div>
        <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-parchment" role="progressbar" aria-valuenow={percent} aria-valuemin={0} aria-valuemax={100} aria-label="Review progress">
          <div className="h-full rounded-full bg-sage-600 transition-[width]" style={{ width: `${percent}%` }} />
        </div>
        {review.itemsAwaitingMyReview > 0 && (
          <p className="mt-2 text-xs text-ink-faint">Signing unlocks once every item is accepted or disputed.</p>
        )}
      </div>
      {error && <Alert tone="danger">{error}</Alert>}

      <RecordView
        detail={detail}
        openRooms
        onOpenPhoto={onOpenPhoto}
        highlightItem={(item) => !item.reviews.some((r) => r.mine)}
        itemFooter={(item) => <ReviewControls item={item} base={base} update={update} />}
      />

      <div className="flex justify-end">
        <Button variant="ghost" loading={pending === "pdf"} onClick={() => void pdf()}>
          Download draft PDF
        </Button>
      </div>
    </div>
  );
}

function ReviewControls({ item, base, update }: { item: InspectionItem; base: string; update: Props["update"] }) {
  const { api } = useAuth();
  const mine = item.reviews.find((r) => r.mine);
  const [disputing, setDisputing] = useState(false);
  const [comment, setComment] = useState(mine?.decision === "DISPUTED" ? (mine.comment ?? "") : "");
  const [pending, setPending] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  async function decide(decision: "ACCEPTED" | "DISPUTED", event?: FormEvent) {
    event?.preventDefault();
    if (decision === "DISPUTED" && !comment.trim()) {
      setError("Say what you disagree with.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const next = await api<InspectionDetail>(`${base}/items/${item.id}/review`, {
        method: "PUT",
        json: { decision, comment: decision === "DISPUTED" ? comment.trim() : null },
      });
      update(() => next);
      setDisputing(false);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  async function addPhotos(files: FileList | null) {
    if (!files?.length) return;
    setUploading(true);
    setError(null);
    try {
      for (const file of Array.from(files)) {
        const blob = await compressPhoto(file);
        const form = new FormData();
        form.append("file", blob, "dispute.jpg");
        const photo = await api<Photo>(`${base}/items/${item.id}/photos`, { method: "POST", form });
        update((d) => ({
          ...d,
          rooms: d.rooms.map((r) => ({
            ...r,
            items: r.items.map((i) => (i.id === item.id ? { ...i, photos: [...i.photos, photo] } : i)),
          })),
        }));
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setUploading(false);
    }
  }

  return (
    <div className="mt-3">
      {disputing ? (
        <form onSubmit={(e) => void decide("DISPUTED", e)} className="space-y-2 rounded-xl border border-danger/25 bg-paper p-3">
          <label htmlFor={`dispute-${item.id}`} className="text-sm font-medium text-ink">
            What&apos;s wrong with this entry?
          </label>
          <Textarea
            id={`dispute-${item.id}`}
            rows={2}
            maxLength={1000}
            value={comment}
            onChange={(e) => setComment(e.target.value)}
            placeholder="e.g. The crack was already there before; see my photo."
            autoFocus
            className="text-sm"
          />
          <div className="flex flex-wrap items-center justify-between gap-2">
            <button
              type="button"
              onClick={() => fileInput.current?.click()}
              className="text-sm font-medium text-sage-700 underline-offset-4 hover:underline"
              disabled={uploading}
            >
              {uploading ? <Spinner className="inline size-4" /> : "+ Add my photo"}
            </button>
            <input ref={fileInput} type="file" accept="image/*" capture="environment" multiple className="hidden" onChange={(e) => { void addPhotos(e.target.files); e.target.value = ""; }} />
            <div className="flex gap-2">
              <Button variant="ghost" size="sm" onClick={() => setDisputing(false)}>
                Cancel
              </Button>
              <Button type="submit" variant="danger" size="sm" loading={pending}>
                Save dispute
              </Button>
            </div>
          </div>
        </form>
      ) : (
        <div className="flex flex-wrap items-center gap-2">
          <Button
            size="sm"
            variant={mine?.decision === "ACCEPTED" ? "primary" : "secondary"}
            loading={pending}
            aria-pressed={mine?.decision === "ACCEPTED"}
            onClick={() => void decide("ACCEPTED")}
          >
            {mine?.decision === "ACCEPTED" ? "Accepted ✓" : "Accept"}
          </Button>
          <Button
            size="sm"
            variant="danger"
            aria-pressed={mine?.decision === "DISPUTED"}
            onClick={() => setDisputing(true)}
          >
            {mine?.decision === "DISPUTED" ? "Edit dispute" : "Dispute"}
          </Button>
        </div>
      )}
      {error && <p className="mt-2 text-sm text-danger" role="alert">{error}</p>}
    </div>
  );
}

// ---------------- waiting for others ----------------

function AwaitingView({ detail, update, onOpenPhoto }: ViewProps) {
  const { pending, error, run, pdf } = useInspectionActions(detail, update);
  const [confirmReopen, setConfirmReopen] = useState(false);
  const { summary, review } = detail;

  return (
    <div className="space-y-6">
      <Card>
        <CardHeader
          title="Waiting for signatures"
          description={
            summary.reviewDeadline
              ? `Review deadline: ${formatDateTime(summary.reviewDeadline)}. Disputes stay on the record; silence is recorded as “no response”, never as agreement.`
              : undefined
          }
          action={
            <Button variant="secondary" size="sm" loading={pending === "pdf"} onClick={() => void pdf()}>
              Draft PDF
            </Button>
          }
        />
        <CardBody className="space-y-5">
          <Signatures detail={detail} />
          {review.disputedItems > 0 && (
            <Alert tone="warning">
              {review.disputedItems} {review.disputedItems === 1 ? "item has" : "items have"} been disputed. They&apos;re
              highlighted below with the reviewer&apos;s reason.
            </Alert>
          )}
          {review.canFinalize ? (
            <div className="flex flex-col gap-3 rounded-xl border border-sage-300/60 bg-sage-50 px-4 py-3 sm:flex-row sm:items-center sm:justify-between">
              <p className="text-sm text-sage-900">
                {review.awaitingSignatureFrom.length === 0
                  ? "Everyone has signed. Lock the record to make it final."
                  : "The review deadline has passed. You can lock the record now; anyone who hasn't signed is recorded as no response."}
              </p>
              <Button loading={pending === "finalize"} onClick={() => void run("finalize", "/finalize")} className="shrink-0">
                Lock record
              </Button>
            </div>
          ) : (
            <p className="text-sm text-ink-soft">
              Waiting for {review.awaitingSignatureFrom.join(", ")}. We emailed them a link. The record locks automatically when
              everyone has signed.
            </p>
          )}
          {error && <Alert tone="danger">{error}</Alert>}
        </CardBody>
      </Card>

      <RecordView detail={detail} onOpenPhoto={onOpenPhoto} openRooms={review.disputedItems > 0} highlightItem={(i) => i.reviews.some((r) => r.decision === "DISPUTED")} />

      {review.canReopen && (
        <div className="flex flex-col gap-3 rounded-xl border border-line px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
          <p className="text-sm text-ink-soft">
            Need to correct the record, for example after a dispute? Reopening clears all reviews and signatures, and is
            recorded in the activity log.
          </p>
          {confirmReopen ? (
            <div className="flex shrink-0 gap-2">
              <Button variant="ghost" size="sm" onClick={() => setConfirmReopen(false)}>
                Keep it
              </Button>
              <Button variant="danger" size="sm" loading={pending === "reopen"} onClick={() => void run("reopen", "/reopen")}>
                Yes, reopen
              </Button>
            </div>
          ) : (
            <Button variant="secondary" className="shrink-0" onClick={() => setConfirmReopen(true)}>
              Reopen inspection
            </Button>
          )}
        </div>
      )}
    </div>
  );
}

function Signatures({ detail }: { detail: InspectionDetail }) {
  const { tenancy } = useTenancy();
  return (
    <ul className="divide-y divide-line rounded-xl border border-line">
      {tenancy.members.map((m) => {
        const signoff = detail.signoffs.find((s) => s.userId === m.userId);
        return (
          <li key={m.userId} className="flex flex-wrap items-center justify-between gap-2 px-4 py-3">
            <div>
              <p className="font-medium text-ink">
                {m.displayName}
                {m.isMe && <span className="font-normal text-ink-faint"> (you)</span>}
              </p>
              <p className="text-sm text-ink-soft">{ROLE_LABEL[m.role]}</p>
            </div>
            {signoff?.outcome === "SIGNED" ? (
              <Badge tone="success">Signed {formatDateTime(signoff.at)}</Badge>
            ) : signoff?.outcome === "NO_RESPONSE" ? (
              <Badge tone="danger">No response</Badge>
            ) : (
              <Badge tone="warning">Awaiting signature</Badge>
            )}
          </li>
        );
      })}
    </ul>
  );
}

// ---------------- locked ----------------

function LockedView({ detail, update, onOpenPhoto }: ViewProps) {
  const { api } = useAuth();
  const { base, pending, error, pdf } = useInspectionActions(detail, update);
  const { summary } = detail;
  const [verification, setVerification] = useState<Verification | null>(null);
  const [verifyError, setVerifyError] = useState<string | null>(null);
  const [checking, setChecking] = useState(false);

  async function verify() {
    setChecking(true);
    setVerifyError(null);
    try {
      setVerification(await api<Verification>(`${base}/verify`));
    } catch (e) {
      setVerifyError(errorMessage(e));
    } finally {
      setChecking(false);
    }
  }

  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-sage-300/60 bg-sage-50 px-5 py-4">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
          <div>
            <p className="font-medium text-sage-900">
              {summary.type === "MOVE_IN" ? "Move-in" : "Move-out"} record locked
            </p>
            <p className="mt-1 text-sm text-sage-900/80">
              Locked {summary.lockedAt && formatDateTime(summary.lockedAt)}. Nobody, including Rentora, can change it now;
              later corrections are added below as dated amendments.
            </p>
          </div>
          <Button className="shrink-0" loading={pending === "pdf"} onClick={() => void pdf()}>
            Download PDF report
          </Button>
        </div>
        {error && <Alert tone="danger" className="mt-3">{error}</Alert>}
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader title="Signatures" />
          <CardBody>
            <Signatures detail={detail} />
          </CardBody>
        </Card>
        <Card>
          <CardHeader title="Record fingerprint" description="SHA-256 over every item, photo, review and signature at locking." />
          <CardBody className="space-y-4">
            <p className="font-mono text-xs break-all text-ink">{summary.recordHash}</p>
            <Button variant="secondary" size="sm" loading={checking} onClick={() => void verify()}>
              Verify integrity
            </Button>
            {verification &&
              (verification.intact ? (
                <Alert tone="success" title="Intact">
                  The record matches its fingerprint and all {verification.photosChecked} photos match theirs. Checked{" "}
                  {formatDateTime(verification.checkedAt)}.
                </Alert>
              ) : (
                <Alert tone="danger" title="Integrity problem">
                  {verification.recordMatches ? "The record matches, but " : "The record doesn't match its fingerprint, and "}
                  {verification.photosMismatched} of {verification.photosChecked} photos don&apos;t match their fingerprints.
                  Keep your downloaded PDF and contact support.
                </Alert>
              ))}
            {verifyError && <Alert tone="danger">{verifyError}</Alert>}
          </CardBody>
        </Card>
      </div>

      <Amendments detail={detail} update={update} base={base} />

      <div>
        <h2 className="mb-3 text-2xl text-ink">Full record</h2>
        <RecordView detail={detail} onOpenPhoto={onOpenPhoto} />
      </div>
    </div>
  );
}

function Amendments({ detail, update, base }: { detail: InspectionDetail; update: Props["update"]; base: string }) {
  const { api } = useAuth();
  const [text, setText] = useState("");
  const [itemId, setItemId] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const items = detail.rooms.flatMap((r) => r.items.map((i) => ({ id: i.id, label: `${r.name}: ${i.name}` })));

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!text.trim()) {
      setError("Write the correction or addition.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const next = await api<InspectionDetail>(`${base}/amendments`, {
        method: "POST",
        json: { itemId: itemId || null, text: text.trim() },
      });
      update(() => next);
      setText("");
      setItemId("");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader title="Amendments" description="Dated notes added after locking. They never change the original entries." />
      <CardBody className="space-y-5">
        {detail.amendments.length === 0 ? (
          <p className="text-sm text-ink-faint">None yet.</p>
        ) : (
          <ol className="space-y-3">
            {detail.amendments.map((a) => (
              <li key={a.id} className="rounded-lg border border-line bg-ivory/50 px-4 py-3">
                <p className="text-sm text-ink">{a.text}</p>
                <p className="mt-1 text-xs text-ink-faint">
                  {a.authorName}, {formatDateTime(a.createdAt)}
                  {a.itemName && <> · about {a.itemName}</>}
                </p>
              </li>
            ))}
          </ol>
        )}
        <form onSubmit={submit} noValidate className="space-y-3 border-t border-line pt-5">
          <Field id="amend-item" label="About" optional>
            <Select {...fieldAria("amend-item")} value={itemId} onChange={(e) => setItemId(e.target.value)}>
              <option value="">The inspection in general</option>
              {items.map((i) => (
                <option key={i.id} value={i.id}>
                  {i.label}
                </option>
              ))}
            </Select>
          </Field>
          <Field id="amend-text" label="Amendment" error={error}>
            <Textarea
              {...fieldAria("amend-text", error)}
              rows={3}
              maxLength={2000}
              value={text}
              onChange={(e) => setText(e.target.value)}
              placeholder="e.g. The landlord replaced the bathroom tap washer on 3 Feb."
            />
          </Field>
          <div className="flex justify-end">
            <Button type="submit" variant="secondary" loading={pending}>
              Add amendment
            </Button>
          </div>
        </form>
      </CardBody>
    </Card>
  );
}
