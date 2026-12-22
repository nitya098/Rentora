"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Field, Input, fieldAria } from "@/components/ui/field";
import { OtpInput } from "@/components/ui/otp-input";
import { PageSpinner } from "@/components/ui/spinner";
import { ApiError, errorMessage, request } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { safeNextPath } from "@/lib/auth/redirect";
import type { Session } from "@/lib/auth/types";

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const RESEND_SECONDS = 30;

export function LoginFlow() {
  const router = useRouter();
  const params = useSearchParams();
  const next = safeNextPath(params.get("next"));
  const { status, signIn } = useAuth();

  const [step, setStep] = useState<"email" | "code">("email");
  const [email, setEmail] = useState("");
  const [code, setCode] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [resendIn, setResendIn] = useState(0);

  useEffect(() => {
    if (status === "authenticated" && !pending) router.replace(next);
  }, [status, pending, next, router]);

  useEffect(() => {
    if (resendIn <= 0) return;
    const timer = setTimeout(() => setResendIn((s) => s - 1), 1000);
    return () => clearTimeout(timer);
  }, [resendIn]);

  async function sendCode(event?: FormEvent) {
    event?.preventDefault();
    const trimmed = email.trim();
    if (!EMAIL_PATTERN.test(trimmed)) {
      setError("Enter a valid email address.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      await request("/api/v1/auth/otp/request", { method: "POST", json: { email: trimmed } });
      setEmail(trimmed);
      setCode("");
      setStep("code");
      setResendIn(RESEND_SECONDS);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setPending(false);
    }
  }

  async function verify(value: string) {
    if (value.length !== 6) {
      setError("Enter all 6 digits.");
      return;
    }
    setPending(true);
    setError(null);
    try {
      const session = await request<Session>("/api/v1/auth/otp/verify", {
        method: "POST",
        json: { email, code: value },
      });
      signIn(session);
      const destination = session.isNewUser || !session.user.displayName
        ? `/welcome?next=${encodeURIComponent(next)}`
        : next;
      router.replace(destination);
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? e.message : errorMessage(e));
      setCode("");
      setPending(false);
    }
  }

  if (status === "loading") return <PageSpinner />;

  if (step === "email") {
    return (
      <form onSubmit={sendCode} noValidate className="space-y-6">
        <div>
          <h1 className="text-[34px] leading-tight text-ink">Log in or sign up</h1>
          <p className="mt-2 text-ink-soft">No password needed. We&apos;ll email you a 6-digit code.</p>
        </div>
        {params.get("deleted") === "1" && (
          <Alert tone="success">Your account has been deleted. You can create a new one with the same email any time.</Alert>
        )}
        <Field id="email" label="Email address" error={error}>
          <Input
            {...fieldAria("email", error)}
            type="email"
            autoComplete="email"
            inputMode="email"
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            autoFocus
          />
        </Field>
        <Button type="submit" size="lg" className="w-full" loading={pending}>
          Email me a code
        </Button>
        <p className="text-xs leading-relaxed text-ink-faint">
          New here? Your account is created when you enter your first code.
        </p>
      </form>
    );
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        void verify(code);
      }}
      noValidate
      className="space-y-6"
    >
      <div>
        <h1 className="text-[34px] leading-tight text-ink">Check your email</h1>
        <p className="mt-2 text-ink-soft">
          We sent a code to <span className="font-medium text-ink">{email}</span>. It expires in 10 minutes.
        </p>
      </div>
      <div className="space-y-2">
        <OtpInput
          value={code}
          onChange={(v) => {
            setCode(v);
            if (error) setError(null);
          }}
          onComplete={(v) => void verify(v)}
          disabled={pending}
          invalid={Boolean(error)}
          autoFocus
          describedBy={error ? "code-error" : undefined}
        />
        {error && (
          <p id="code-error" className="text-sm text-danger" role="alert">
            {error}
          </p>
        )}
      </div>
      <Button type="submit" size="lg" className="w-full" loading={pending}>
        Verify and continue
      </Button>
      <div className="flex items-center justify-between text-sm">
        <button
          type="button"
          className="text-ink-soft underline-offset-4 hover:text-ink hover:underline"
          onClick={() => {
            setStep("email");
            setError(null);
          }}
        >
          Use a different email
        </button>
        <button
          type="button"
          className="font-medium text-sage-700 underline-offset-4 hover:underline disabled:text-ink-faint disabled:no-underline"
          disabled={resendIn > 0 || pending}
          onClick={() => void sendCode()}
        >
          {resendIn > 0 ? `Resend in ${resendIn}s` : "Resend code"}
        </button>
      </div>
      {resendIn === 0 && !error && (
        <Alert tone="info">Can&apos;t find it? Check spam, or wait a minute before resending.</Alert>
      )}
    </form>
  );
}
