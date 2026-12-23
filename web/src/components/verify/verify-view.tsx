"use client";

import { useParams, useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { Alert, Badge } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody } from "@/components/ui/card";
import { Field, Input, fieldAria } from "@/components/ui/field";
import { Logo } from "@/components/ui/logo";
import { PageSpinner } from "@/components/ui/spinner";
import { errorMessage, request } from "@/lib/api";
import { formatDateTime } from "@/lib/format";
import { displayCode, normalizeCode, sha256Hex, type VerifiedDocument } from "@/lib/verify";
import { MAIN_ID } from "@/components/ui/skip-link";

function Shell({ children }: { children: ReactNode }) {
  return (
    <div className="flex flex-1 flex-col px-6 py-8 sm:px-12">
      <header>
        <Logo />
      </header>
      <main id={MAIN_ID} tabIndex={-1} className="mx-auto w-full max-w-xl flex-1 py-12">{children}</main>
      <footer className="text-center text-xs text-ink-faint">Rentora keeps a fingerprint of every report, receipt and statement it issues.</footer>
    </div>
  );
}

/** Enter a code from a Rentora PDF. */
export function VerifyStart() {
  const router = useRouter();
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);
  function submit(e: FormEvent) {
    e.preventDefault();
    const normalized = normalizeCode(code);
    if (!normalized) {
      setError("A code has 12 letters and digits, like 7K3M-QX2P-9RTD. It's at the bottom of every page of the PDF.");
      return;
    }
    router.push(`/verify/${normalized}`);
  }
  return (
    <Shell>
      <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Verify a document</p>
      <h1 className="mt-2 text-4xl text-ink">Is this Rentora document genuine?</h1>
      <p className="mt-3 text-ink-soft">
        Every inspection report, rent receipt and deposit statement from Rentora carries a code and a QR code. Enter
        the code to see what Rentora issued, then check your copy against it.
      </p>
      <form onSubmit={submit} noValidate className="mt-8 space-y-4">
        <Field id="code" label="Document code" error={error}>
          <Input {...fieldAria("code", error)} value={code} autoCapitalize="characters" autoComplete="off" placeholder="XXXX-XXXX-XXXX"
            onChange={(e) => setCode(e.target.value)} className="font-mono tracking-wider" />
        </Field>
        <Button type="submit">Look it up</Button>
      </form>
    </Shell>
  );
}

type Check = { state: "idle" } | { state: "checking"; name: string } | { state: "match"; name: string } | { state: "mismatch"; name: string; hash: string };

/** What Rentora issued under a code, and an in-browser check of a copy. */
export function VerifyResult() {
  const { code } = useParams<{ code: string }>();
  const [doc, setDoc] = useState<VerifiedDocument | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [check, setCheck] = useState<Check>({ state: "idle" });
  const input = useRef<HTMLInputElement>(null);
  const normalized = normalizeCode(code);

  useEffect(() => {
    if (!normalized) return;
    request<VerifiedDocument>(`/api/v1/verify/${normalized}`, { credentials: "omit" })
      .then(setDoc)
      .catch((e) => setError(errorMessage(e)));
  }, [normalized]);

  async function compare(file: File) {
    setCheck({ state: "checking", name: file.name });
    const hash = await sha256Hex(file);
    setCheck(hash === doc!.sha256 ? { state: "match", name: file.name } : { state: "mismatch", name: file.name, hash });
  }

  if (!normalized) {
    return (
      <Shell>
        <Alert tone="danger" title="That isn't a document code">Codes have 12 letters and digits, like 7K3M-QX2P-9RTD.</Alert>
      </Shell>
    );
  }
  if (error) {
    return (
      <Shell>
        <h1 className="text-3xl text-ink">{displayCode(normalized)}</h1>
        <Alert tone="danger" title="Not a Rentora document" className="mt-6">{error}</Alert>
      </Shell>
    );
  }
  if (!doc) return <Shell><PageSpinner label="Looking up the code" /></Shell>;

  return (
    <Shell>
      <p className="text-xs font-medium tracking-wide text-sage-700 uppercase">Issued by Rentora</p>
      <h1 className="mt-2 text-4xl text-ink">{doc.title}</h1>
      <Card className="mt-6">
        <CardBody>
          <dl className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-6 gap-y-2 text-sm">
            <dt className="text-ink-soft">Code</dt><dd className="font-mono text-ink">{displayCode(doc.code)}</dd>
            <dt className="text-ink-soft">Document</dt><dd className="text-ink">{doc.kind}</dd>
            <dt className="text-ink-soft">Issued</dt><dd className="text-ink">{formatDateTime(doc.issuedAt)}</dd>
            <dt className="text-ink-soft">Property in</dt><dd className="text-ink">{doc.city}</dd>
            <dt className="text-ink-soft">Size</dt><dd className="text-ink">{doc.pages} {doc.pages === 1 ? "page" : "pages"}, {(doc.sizeBytes / 1024).toFixed(0)} KB</dd>
            <dt className="text-ink-soft">Fingerprint</dt><dd className="font-mono text-xs break-all text-ink-soft">{doc.sha256}</dd>
          </dl>
        </CardBody>
      </Card>

      <h2 className="mt-10 text-2xl text-ink">Check your copy</h2>
      <p className="mt-2 text-ink-soft">
        Choose the PDF you were given. Your browser computes its fingerprint and compares it; the file isn&apos;t
        uploaded anywhere.
      </p>
      <input ref={input} type="file" accept="application/pdf,.pdf" className="sr-only" tabIndex={-1} aria-label="Choose the PDF to check"
        onChange={(e) => { const f = e.target.files?.[0]; e.target.value = ""; if (f) void compare(f); }} />
      <Button className="mt-4" variant="secondary" loading={check.state === "checking"} onClick={() => input.current?.click()}>
        Choose the PDF
      </Button>
      <div aria-live="polite" className="mt-4">
        {check.state === "match" && (
          <Alert tone="success" title="Genuine and unchanged">
            <span className="block"><Badge tone="success">Match</Badge> {check.name} is exactly the document Rentora issued under this code.</span>
          </Alert>
        )}
        {check.state === "mismatch" && (
          <Alert tone="danger" title="This copy doesn't match">
            {check.name} differs from what Rentora issued under this code: it was changed, or it&apos;s a different
            document (each download gets its own code; check the code printed on this copy). Ask for the original, or
            download it again from Rentora.
          </Alert>
        )}
      </div>
    </Shell>
  );
}
