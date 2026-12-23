"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardBody, CardHeader } from "@/components/ui/card";
import { OtpInput } from "@/components/ui/otp-input";
import { errorMessage } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import type { DeletionPreview } from "@/lib/privacy/types";

const STATUS_LABEL: Record<string, string> = { PENDING_CONFIRMATION: "being confirmed", ACTIVE: "active" };

/** Profile section for data rights: download everything, or delete the account (two steps, emailed code). */
export function YourData() {
  const { user, download } = useAuth();
  const [downloading, setDownloading] = useState(false);
  const [downloadError, setDownloadError] = useState<string | null>(null);

  async function exportData() {
    setDownloading(true);
    setDownloadError(null);
    try {
      await download("/api/v1/me/export", "rentora-data.zip");
    } catch (e) {
      setDownloadError(errorMessage(e));
    } finally {
      setDownloading(false);
    }
  }

  return (
    <Card>
      <CardHeader
        title="Your data"
        description="Download everything Rentora holds about you, or delete your account."
      />
      <CardBody className="space-y-6">
        <div className="space-y-3">
          <p className="text-sm leading-relaxed text-ink-soft">
            A ZIP with your account, the tenancies you belong to, what you recorded in them, your notifications and
            sign-in history, and the photos you uploaded.
          </p>
          {downloadError && <Alert tone="danger">{downloadError}</Alert>}
          <Button variant="secondary" onClick={exportData} loading={downloading}>
            Download my data
          </Button>
        </div>
        <div className="border-t border-line pt-6">
          {user?.demo ? (
            <p className="text-sm leading-relaxed text-ink-soft">
              This is a demo account: it and everything in it are deleted when the demo ends. Use &ldquo;End demo&rdquo;
              at the top of the page to delete it now.
            </p>
          ) : (
            <DeleteAccount email={user?.email ?? ""} />
          )}
        </div>
        <p className="text-sm text-ink-faint">
          How we use and keep your data: <Link href="/privacy" className="text-sage-700 underline underline-offset-2">privacy notice</Link>.
          {user?.termsAcceptedAt && (
            <> You accepted version {user.termsVersion} on {new Date(user.termsAcceptedAt).toLocaleDateString("en-IN", { dateStyle: "long" })}.</>
          )}
        </p>
      </CardBody>
    </Card>
  );
}

type Step = "idle" | "checking" | "confirm" | "code";

function DeleteAccount({ email }: { email: string }) {
  const { api } = useAuth();
  const router = useRouter();
  const [step, setStep] = useState<Step>("idle");
  const [preview, setPreview] = useState<DeletionPreview | null>(null);
  const [code, setCode] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function start() {
    setStep("checking");
    setError(null);
    try {
      setPreview(await api<DeletionPreview>("/api/v1/me/delete"));
      setStep("confirm");
    } catch (e) {
      setError(errorMessage(e));
      setStep("idle");
    }
  }

  async function sendCode() {
    setPending(true);
    setError(null);
    try {
      await api<void>("/api/v1/me/delete/request", { method: "POST" });
      setCode("");
      setStep("code");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  async function confirm(value = code) {
    if (value.length !== 6) {
      setError("Enter the 6-digit code from the email.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await api<void>("/api/v1/me/delete", { method: "POST", json: { code: value } });
    } catch (e) {
      setError(errorMessage(e));
      setPending(false);
      return;
    }
    // The goodbye page signs out, away from the signed-in pages and their redirect to login.
    router.replace("/goodbye");
  }

  function cancel() {
    setStep("idle");
    setError(null);
    setCode("");
  }

  return (
    <div className="space-y-3">
      <h3 className="font-medium text-ink">Delete your account</h3>
      {step === "idle" || step === "checking" ? (
        <>
          <p className="text-sm leading-relaxed text-ink-soft">
            Erases your email, name, notifications and settings. Records you share with others in a tenancy stay for
            them, shown as &ldquo;Deleted user&rdquo;. This can&apos;t be undone.
          </p>
          {error && <Alert tone="danger">{error}</Alert>}
          <Button variant="ghost" className="text-danger" onClick={start} loading={step === "checking"}>
            Delete my account…
          </Button>
        </>
      ) : step === "confirm" && preview ? (
        preview.allowed ? (
          <>
            <Alert tone="warning">
              Deleting can&apos;t be undone. Download your data first if you want a copy.
              {preview.draftsToCancel.length > 0 && (
                <>
                  {" "}
                  {preview.draftsToCancel.length === 1 ? "Your draft tenancy" : "Your draft tenancies"}{" "}
                  ({preview.draftsToCancel.map((t) => t.property).join(", ")}) will be cancelled.
                </>
              )}
            </Alert>
            <p className="text-sm text-ink-soft">We&apos;ll email a confirmation code to {email}.</p>
            {error && <Alert tone="danger">{error}</Alert>}
            <div className="flex flex-wrap gap-3">
              <Button variant="danger" onClick={sendCode} loading={pending}>
                Email me a code
              </Button>
              <Button variant="ghost" onClick={cancel}>
                Keep my account
              </Button>
            </div>
          </>
        ) : (
          <>
            <Alert tone="info">
              You can&apos;t delete your account while a tenancy is in progress, because the other party relies on it:{" "}
              {preview.blocking.map((t, i) => (
                <span key={t.tenancyId}>
                  {i > 0 && ", "}
                  <Link href={`/app/tenancies/${t.tenancyId}`} className="underline underline-offset-2">
                    {t.property}
                  </Link>{" "}
                  ({STATUS_LABEL[t.status] ?? t.status.toLowerCase()})
                </span>
              ))}
              . End or cancel it first.
            </Alert>
            <Button variant="ghost" onClick={cancel}>
              Close
            </Button>
          </>
        )
      ) : step === "code" ? (
        <>
          <p className="text-sm text-ink-soft" id="delete-code-hint">
            Enter the code we sent to {email}. It expires in 10 minutes.
          </p>
          <OtpInput
            value={code}
            onChange={setCode}
            onComplete={(value) => void confirm(value)}
            disabled={pending}
            invalid={!!error}
            describedBy="delete-code-hint"
            label="Confirmation code"
            autoFocus
          />
          {error && <Alert tone="danger">{error}</Alert>}
          <div className="flex flex-wrap gap-3">
            <Button variant="danger" onClick={() => void confirm()} loading={pending}>
              Delete my account
            </Button>
            <Button variant="ghost" onClick={cancel} disabled={pending}>
              Keep my account
            </Button>
          </div>
        </>
      ) : null}
    </div>
  );
}
