"use client";

import { ScrollRegion } from "@/components/ui/scroll-region";
import { useRef, useState, type ChangeEvent, type FormEvent, type ReactNode } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { Field, Input, Textarea, fieldAria } from "@/components/ui/field";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/cn";
import { formatDateTime } from "@/lib/format";
import {
  MAX_PDF_BYTES,
  readerLabel,
  type Agreement,
  type Analysis,
  type ClauseRef,
  type Question,
  type Severity,
} from "@/lib/agreement/types";

type Props = { tenancyId: string; agreement: Agreement; onChange: (next: Agreement) => void };

/** The Agreement tab: the signed agreement, explained in plain English with every point tied to its clause. */
export function AgreementView({ tenancyId, agreement, onChange }: Props) {
  const base = `/api/v1/tenancies/${tenancyId}/agreement`;
  const [focused, setFocused] = useState<number | null>(null);
  const [clausesOpen, setClausesOpen] = useState(false);

  function showClause(n: number) {
    setFocused(n);
    setClausesOpen(true);
    // Wait for the clause list to open before scrolling to it.
    requestAnimationFrame(() => document.getElementById(`clause-${n}`)?.scrollIntoView?.({ block: "center", behavior: "smooth" }));
  }

  if (!agreement.document) {
    return <AddAgreement base={base} agreement={agreement} onChange={onChange} />;
  }

  const cite = (numbers: number[]) => <Citations numbers={numbers} onShow={showClause} />;
  return (
    <div className="space-y-6">
      <DocumentBar base={base} agreement={agreement} onChange={onChange} />
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,380px)] lg:items-start">
        <div className="min-w-0 space-y-6">
          {agreement.analysis ? (
            <Explanation base={base} agreement={agreement} analysis={agreement.analysis} onChange={onChange} cite={cite} />
          ) : (
            <ExplainPrompt base={base} agreement={agreement} onChange={onChange} />
          )}
          {agreement.actions.ask && (
            <Ask base={base} agreement={agreement} onChange={onChange} cite={cite} />
          )}
        </div>
        <Clauses
          clauses={agreement.clauses}
          focused={focused}
          open={clausesOpen}
          onToggle={setClausesOpen}
        />
      </div>
    </div>
  );
}

// ---- Adding an agreement ----

function AddAgreement({ base, agreement, onChange }: { base: string; agreement: Agreement; onChange: (a: Agreement) => void }) {
  const [mode, setMode] = useState<"pdf" | "text">("pdf");
  return (
    <Card className="max-w-3xl">
      <CardBody className="space-y-4 py-8">
        <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Rental agreement</p>
        <h2 className="text-3xl text-ink">Know what you signed</h2>
        <p className="text-ink-soft">
          Add your rental agreement and Rentora explains it in plain English: the money, the dates, the notice, and the
          clauses worth a second look. Every point links to the clause it comes from, and is checked against the
          agreement&apos;s own words. It also flags anything that differs from what you both recorded here.
        </p>
        <PrivacyNote agreement={agreement} />
        {agreement.actions.upload ? (
          <>
            <div role="tablist" aria-label="How to add the agreement" className="flex gap-2">
              <TabButton selected={mode === "pdf"} onClick={() => setMode("pdf")}>
                Upload a PDF
              </TabButton>
              <TabButton selected={mode === "text"} onClick={() => setMode("text")}>
                Paste the text
              </TabButton>
            </div>
            {mode === "pdf" ? (
              <PdfPicker base={base} onChange={onChange} label="Choose the agreement PDF" />
            ) : (
              <PasteForm base={base} onChange={onChange} />
            )}
          </>
        ) : (
          <Alert tone="info">This tenancy is closed, so an agreement can no longer be added.</Alert>
        )}
      </CardBody>
    </Card>
  );
}

function TabButton({ selected, onClick, children }: { selected: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      role="tab"
      aria-selected={selected}
      onClick={onClick}
      className={cn(
        "rounded-full border px-4 py-1.5 text-sm transition-colors",
        selected ? "border-sage-600 bg-sage-50 text-sage-900" : "border-line text-ink-soft hover:bg-parchment",
      )}
    >
      {children}
    </button>
  );
}

function PrivacyNote({ agreement }: { agreement: Agreement }) {
  return agreement.ai.enabled ? (
    <p className="text-sm text-ink-faint">
      To explain it, the agreement&apos;s text is sent to {agreement.ai.providerName ?? "an AI service"} with ID numbers,
      phone numbers and email addresses removed. Only the two of you can see the agreement in Rentora.
    </p>
  ) : (
    <p className="text-sm text-ink-faint">
      Rentora reads it on its own servers; nothing is sent to an AI service. Only the two of you can see it.
    </p>
  );
}

function PdfPicker({ base, onChange, label, variant = "primary", size = "md" }: {
  base: string;
  onChange: (a: Agreement) => void;
  label: string;
  variant?: "primary" | "secondary";
  size?: "md" | "sm";
}) {
  const { api } = useAuth();
  const input = useRef<HTMLInputElement>(null);
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function pick(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    e.target.value = "";
    if (!file) return;
    if (file.size > MAX_PDF_BYTES) {
      setError("The PDF must be under 10 MB.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const form = new FormData();
      form.append("file", file, file.name);
      onChange(await api<Agreement>(base, { method: "POST", form }));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setPending(false);
    }
  }

  return (
    <div className="space-y-2">
      <input ref={input} type="file" accept="application/pdf,.pdf" className="sr-only" aria-label={label} onChange={pick} tabIndex={-1} />
      <Button variant={variant} size={size} loading={pending} onClick={() => input.current?.click()}>
        {pending ? "Reading the PDF" : label}
      </Button>
      {error && <Alert tone="danger">{error}</Alert>}
    </div>
  );
}

function PasteForm({ base, onChange }: { base: string; onChange: (a: Agreement) => void }) {
  const { api } = useAuth();
  const [title, setTitle] = useState("");
  const [text, setText] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (text.trim().length < 200) {
      setError("Paste the whole agreement (at least 200 characters).");
      return;
    }
    setPending(true);
    setError(null);
    try {
      onChange(await api<Agreement>(`${base}/text`, { method: "POST", json: { title: title.trim() || null, text } }));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setPending(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-3" noValidate>
      <Field id="agreement-title" label="Name" optional>
        <Input id="agreement-title" value={title} maxLength={200} placeholder="Rental agreement" onChange={(e) => setTitle(e.target.value)} />
      </Field>
      <Field id="agreement-text" label="Agreement text" hint="Keep the clause numbers if it has them." error={error}>
        <Textarea
          rows={10}
          value={text}
          maxLength={150_000}
          onChange={(e) => setText(e.target.value)}
          {...fieldAria("agreement-text", error, true)}
        />
      </Field>
      <Button type="submit" loading={pending}>
        Add the agreement
      </Button>
    </form>
  );
}

// ---- The document ----

function DocumentBar({ base, agreement, onChange }: { base: string; agreement: Agreement; onChange: (a: Agreement) => void }) {
  const { api, download } = useAuth();
  const doc = agreement.document!;
  const [confirming, setConfirming] = useState(false);
  const [pending, setPending] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  async function remove() {
    setPending("remove");
    setError(null);
    try {
      onChange(await api<Agreement>(base, { method: "DELETE" }));
    } catch (e) {
      setError(errorMessage(e));
      setPending(null);
    }
  }

  return (
    <Card>
      <CardBody className="flex flex-wrap items-center justify-between gap-4">
        <div className="min-w-0">
          <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Rental agreement</p>
          <h2 className="truncate text-2xl text-ink">{doc.fileName}</h2>
          <p className="text-sm text-ink-soft">
            {doc.source === "PDF" ? `${doc.pageCount} ${doc.pageCount === 1 ? "page" : "pages"}` : "Pasted text"} ·{" "}
            {agreement.clauses.length} clauses · added by {doc.uploadedByMe ? "you" : doc.uploadedBy} on {formatDateTime(doc.uploadedAt)}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {doc.hasFile && (
            <Button
              variant="secondary"
              size="sm"
              loading={pending === "download"}
              onClick={async () => {
                setPending("download");
                try {
                  await download(`${base}/file`, doc.fileName);
                } catch (e) {
                  setError(errorMessage(e));
                } finally {
                  setPending(null);
                }
              }}
            >
              Download
            </Button>
          )}
          {agreement.actions.upload && <PdfPicker base={base} onChange={onChange} label="Replace" variant="secondary" size="sm" />}
          {agreement.actions.delete &&
            (confirming ? (
              <>
                <Button variant="danger" size="sm" loading={pending === "remove"} onClick={() => void remove()}>
                  Remove the agreement
                </Button>
                <Button variant="ghost" size="sm" onClick={() => setConfirming(false)}>
                  Keep it
                </Button>
              </>
            ) : (
              <Button variant="ghost" size="sm" onClick={() => setConfirming(true)}>
                Remove
              </Button>
            ))}
        </div>
        {error && <Alert tone="danger" className="w-full">{error}</Alert>}
      </CardBody>
    </Card>
  );
}

function useExplain(base: string, onChange: (a: Agreement) => void) {
  const { api } = useAuth();
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  async function run() {
    setPending(true);
    setError(null);
    try {
      onChange(await api<Agreement>(`${base}/analysis`, { method: "POST" }));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }
  return { pending, error, run };
}

function ExplainPrompt({ base, agreement, onChange }: { base: string; agreement: Agreement; onChange: (a: Agreement) => void }) {
  const explain = useExplain(base, onChange);
  return (
    <Card>
      <CardBody className="space-y-3 py-7">
        <h3 className="text-xl text-ink">Explain this agreement</h3>
        <p className="text-ink-soft">
          Get the key terms in plain English, what to watch out for, and how it compares with what you recorded in
          Rentora. Each point cites its clause.
        </p>
        <PrivacyNote agreement={agreement} />
        <Button size="lg" loading={explain.pending} onClick={() => void explain.run()}>
          {explain.pending ? "Reading the agreement" : "Explain it"}
        </Button>
        {explain.pending && agreement.ai.enabled && (
          <p className="text-sm text-ink-faint" aria-live="polite">
            This can take up to a minute.
          </p>
        )}
        {explain.error && <Alert tone="danger">{explain.error}</Alert>}
      </CardBody>
    </Card>
  );
}

// ---- The explanation ----

type Cite = (numbers: number[]) => ReactNode;

function Explanation({ base, agreement, analysis, onChange, cite }: {
  base: string;
  agreement: Agreement;
  analysis: Analysis;
  onChange: (a: Agreement) => void;
  cite: Cite;
}) {
  const explain = useExplain(base, onChange);
  const differences = agreement.comparison.filter((c) => c.status === "DIFFERS");
  const textTerms = analysis.terms.filter((t) => t.value === null);
  const valueTerms = analysis.terms.filter((t) => t.value !== null);

  return (
    <>
      {differences.length > 0 && (
        <Alert tone="warning" title={differences.length === 1 ? "One term differs from Rentora" : `${differences.length} terms differ from Rentora`}>
          The agreement and what you both confirmed in Rentora don&apos;t match on{" "}
          {differences.map((d) => d.label.toLowerCase()).join(", ")}. Check the clause, then correct whichever is wrong.
        </Alert>
      )}

      {analysis.summary.length > 0 && (
        <Card>
          <CardHeader title="In short" description={readerLabel(analysis)} />
          <CardBody>
            <ul className="space-y-3">
              {analysis.summary.map((p, i) => (
                <li key={i} className="flex gap-3">
                  <span aria-hidden className="mt-2 h-1.5 w-1.5 shrink-0 rounded-full bg-sage-500" />
                  <div className="min-w-0">
                    <span className="text-ink">{p.text}</span> {cite(p.citations)}
                    {!p.verified && <Unconfirmed />}
                  </div>
                </li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}

      {agreement.comparison.length > 0 && (
        <Card>
          <CardHeader title="Agreement and Rentora side by side" description="What the agreement says next to what you both confirmed here." />
          <ScrollRegion label="The agreement compared with Rentora">
            <table className="w-full text-sm">
              <caption className="sr-only">The agreement compared with Rentora</caption>
              <thead className="bg-parchment text-left text-ink-soft">
                <tr>
                  <th scope="col" className="px-6 py-2 font-medium">Term</th>
                  <th scope="col" className="px-3 py-2 font-medium">Agreement</th>
                  <th scope="col" className="px-3 py-2 font-medium">Rentora</th>
                  <th scope="col" className="px-6 py-2 font-medium"><span className="sr-only">Result</span></th>
                </tr>
              </thead>
              <tbody>
                {agreement.comparison.map((c) => (
                  <tr key={c.key} className="border-t border-line">
                    <th scope="row" className="px-6 py-3 text-left font-normal text-ink-soft">{c.label}</th>
                    <td className="px-3 py-3 text-ink">
                      {c.agreement} {cite(c.citations)}
                    </td>
                    <td className="px-3 py-3 text-ink">{c.rentora}</td>
                    <td className="px-6 py-3 text-right">
                      {c.status === "MATCH" ? (
                        <Badge tone="success">Matches</Badge>
                      ) : c.status === "DIFFERS" ? (
                        <Badge tone="warning">Differs</Badge>
                      ) : (
                        <Badge tone="neutral">Not recorded</Badge>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </ScrollRegion>
        </Card>
      )}

      {analysis.terms.length > 0 && (
        <Card>
          <CardHeader title="Key terms" />
          <CardBody>
            <dl className="divide-y divide-line">
              {[...valueTerms, ...textTerms].map((t) => (
                <div key={t.key} className="grid gap-1 py-3 first:pt-0 last:pb-0 sm:grid-cols-[180px_minmax(0,1fr)] sm:gap-4">
                  <dt className="text-sm text-ink-soft">{t.label}</dt>
                  <dd className="min-w-0 space-y-1">
                    <p className="text-ink">
                      {t.value && <span className="font-medium">{t.value}. </span>}
                      {t.summary} {cite(t.citations)}
                    </p>
                    {t.evidence && <Quote text={t.evidence} />}
                    {!t.verified && <Unconfirmed />}
                  </dd>
                </div>
              ))}
            </dl>
          </CardBody>
        </Card>
      )}

      {analysis.watchOuts.length > 0 && (
        <Card>
          <CardHeader title="Worth a closer look" description="Clauses that could cost either of you money or surprise you later." />
          <CardBody className="space-y-3">
            {analysis.watchOuts.map((w, i) => (
              <div key={i} className={cn("rounded-lg border px-4 py-3", SEVERITY_CLASSES[w.severity])}>
                <p className="font-medium text-ink">
                  {w.title} {cite(w.citations)}
                </p>
                <p className="mt-1 text-sm text-ink-soft">{w.explanation}</p>
                {w.evidence && <Quote text={w.evidence} />}
                {!w.verified && <Unconfirmed />}
              </div>
            ))}
          </CardBody>
        </Card>
      )}

      {analysis.notes.length > 0 && (
        <Card>
          <CardHeader title="Also worth knowing" />
          <CardBody>
            <ul className="list-disc space-y-1 pl-5 text-ink-soft">
              {analysis.notes.map((n, i) => (
                <li key={i}>{n}</li>
              ))}
            </ul>
          </CardBody>
        </Card>
      )}

      <div className="flex flex-wrap items-center justify-between gap-3 text-sm text-ink-faint">
        <p>
          {readerLabel(analysis)} · {analysis.verifiedCount} of {analysis.itemCount} points confirmed in the text · requested by{" "}
          {analysis.requestedBy}, {formatDateTime(analysis.createdAt)}. This explains the agreement; it isn&apos;t legal advice.
        </p>
        {agreement.actions.analyze && (
          <Button variant="secondary" size="sm" loading={explain.pending} onClick={() => void explain.run()}>
            Read it again
          </Button>
        )}
      </div>
      {explain.error && <Alert tone="danger">{explain.error}</Alert>}
    </>
  );
}

const SEVERITY_CLASSES: Record<Severity, string> = {
  INFO: "border-line bg-paper",
  CAUTION: "border-warning/25 bg-warning-soft/60",
  WARNING: "border-danger/25 bg-danger-soft/60",
};

function Quote({ text }: { text: string }) {
  return <blockquote className="border-l-2 border-sage-300 pl-3 text-sm text-ink-faint italic">&ldquo;{text}&rdquo;</blockquote>;
}

function Unconfirmed() {
  return (
    <p className="mt-1 text-xs text-warning">
      Couldn&apos;t be confirmed in the agreement&apos;s wording. Read the clause before relying on it.
    </p>
  );
}

function Citations({ numbers, onShow }: { numbers: number[]; onShow: (n: number) => void }) {
  if (numbers.length === 0) return null;
  return (
    <span className="inline-flex flex-wrap gap-1 align-middle">
      {numbers.map((n) => (
        <button
          key={n}
          type="button"
          onClick={() => onShow(n)}
          className="rounded border border-sage-300 bg-sage-50 px-1.5 text-xs leading-5 font-medium text-sage-900 hover:bg-sage-100"
        >
          {/* The accessible name contains the visible "C3" (WCAG 2.5.3, label in name). */}
          <span className="sr-only">Show clause</span> C{n}
        </button>
      ))}
    </span>
  );
}

// ---- Questions ----

function Ask({ base, agreement, onChange, cite }: { base: string; agreement: Agreement; onChange: (a: Agreement) => void; cite: Cite }) {
  const { api } = useAuth();
  const [question, setQuestion] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (question.trim().length < 3) {
      setError("Type a question.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const answer = await api<Question>(`${base}/questions`, { method: "POST", json: { question: question.trim() } });
      onChange({ ...agreement, questions: [answer, ...agreement.questions] });
      setQuestion("");
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setPending(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title="Ask about the agreement"
        description={
          agreement.ai.enabled
            ? "Answers come only from the agreement's clauses. Only you see your questions."
            : "Rentora finds the clauses that answer your question. Only you see your questions."
        }
      />
      <CardBody className="space-y-4">
        <form onSubmit={submit} className="flex flex-col gap-2 sm:flex-row sm:items-start" noValidate>
          <div className="min-w-0 flex-1">
            <label htmlFor="agreement-question" className="sr-only">Your question</label>
            <Input
              value={question}
              maxLength={500}
              placeholder="Can I leave before the 11 months are up?"
              onChange={(e) => setQuestion(e.target.value)}
              {...fieldAria("agreement-question", error)}
            />
            {error && <p id="agreement-question-error" className="mt-1 text-sm text-danger">{error}</p>}
          </div>
          <Button type="submit" loading={pending}>
            Ask
          </Button>
        </form>
        {agreement.questions.length > 0 && (
          <ul className="space-y-4">
            {agreement.questions.map((q) => (
              <li key={q.id} className="border-t border-line pt-4 first:border-t-0 first:pt-0">
                <p className="font-medium text-ink">{q.question}</p>
                <p className="mt-1 text-ink-soft">
                  {q.answer} {q.answered ? cite(q.citations) : cite(q.relevant)}
                </p>
                {q.answered && q.evidence && <Quote text={q.evidence} />}
                {q.answered && !q.verified && <Unconfirmed />}
              </li>
            ))}
          </ul>
        )}
      </CardBody>
    </Card>
  );
}

// ---- Clauses ----

function Clauses({ clauses, focused, open, onToggle }: {
  clauses: ClauseRef[];
  focused: number | null;
  open: boolean;
  onToggle: (open: boolean) => void;
}) {
  const list = (
    <ol className="space-y-2">
      {clauses.map((c) => (
        <li
          key={c.number}
          id={`clause-${c.number}`}
          tabIndex={-1}
          aria-current={focused === c.number ? "true" : undefined}
          className={cn(
            "scroll-mt-24 rounded-lg border px-3 py-2 text-sm transition-colors",
            focused === c.number ? "border-sage-500 bg-sage-50" : "border-transparent",
          )}
        >
          <p className="text-xs font-medium text-ink-faint">
            C{c.number} · {c.label} · page {c.page}
          </p>
          <p className="mt-0.5 whitespace-pre-line text-ink">{c.text}</p>
        </li>
      ))}
    </ol>
  );
  return (
    <aside aria-label="The agreement, clause by clause" className="lg:sticky lg:top-6">
      <Card>
        <div className="flex items-start justify-between gap-3 border-b border-line px-6 py-4">
          <div>
            <h2 className="text-xl text-ink">The agreement</h2>
            <p className="mt-1 hidden text-sm text-ink-soft lg:block">Clause numbers (C1, C2…) are what the explanation cites.</p>
          </div>
          {/* Collapsible on small screens; always shown beside the explanation on large ones. */}
          <Button variant="ghost" size="sm" className="lg:hidden" aria-expanded={open} aria-controls="agreement-clauses" onClick={() => onToggle(!open)}>
            {open ? "Hide clauses" : `Show ${clauses.length} clauses`}
          </Button>
        </div>
        <div
          id="agreement-clauses"
          className={cn("max-h-[70vh] overflow-y-auto px-3 py-3 lg:block lg:max-h-[calc(100vh-10rem)]", open ? "block" : "hidden")}
        >
          {list}
        </div>
      </Card>
    </aside>
  );
}
