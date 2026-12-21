"use client";

import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { AuthLayout } from "@/components/layout/auth-layout";
import { Alert } from "@/components/ui/alert";
import { Button, ButtonLink } from "@/components/ui/button";
import { PageSpinner } from "@/components/ui/spinner";
import { errorMessage, request } from "@/lib/api";
import { useAuth } from "@/lib/auth/auth-context";
import { formatDate, formatPaise } from "@/lib/format";
import { ROLE_LABEL } from "@/lib/tenancy/labels";
import type { InvitePreview } from "@/lib/tenancy/types";

export function InviteView() {
  const { token } = useParams<{ token: string }>();
  const router = useRouter();
  const { status, user, api } = useAuth();
  const [preview, setPreview] = useState<InvitePreview | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [acceptError, setAcceptError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    request<InvitePreview>(`/api/v1/invites/${encodeURIComponent(token)}`, { credentials: "omit" })
      .then(setPreview)
      .catch((e) => setLoadError(errorMessage(e)));
  }, [token]);

  async function accept() {
    setPending(true);
    setAcceptError(null);
    try {
      const { tenancyId } = await api<{ tenancyId: string }>(`/api/v1/invites/${encodeURIComponent(token)}/accept`, {
        method: "POST",
      });
      router.replace(`/app/tenancies/${tenancyId}`);
    } catch (e) {
      setAcceptError(errorMessage(e));
      setPending(false);
    }
  }

  const loginHref = `/login?next=${encodeURIComponent(`/invite/${token}`)}`;

  return (
    <AuthLayout>
      {loadError ? (
        <div className="space-y-5">
          <h1 className="text-[34px] leading-tight text-ink">This invite can&apos;t be used</h1>
          <p className="text-ink-soft">{loadError}</p>
          <ButtonLink href="/app" variant="secondary">
            Go to Rentora
          </ButtonLink>
        </div>
      ) : !preview || status === "loading" ? (
        <PageSpinner label="Loading invite" />
      ) : (
        <div className="space-y-6">
          <div>
            <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">You&apos;re invited</p>
            <h1 className="mt-2 text-[34px] leading-tight text-ink">{preview.propertyNickname}</h1>
            <p className="mt-2 text-ink-soft">
              {preview.invitedBy} invited you to join this tenancy in {preview.city} as the{" "}
              <span className="font-medium text-ink">{ROLE_LABEL[preview.role].toLowerCase()}</span>.
            </p>
          </div>
          <dl className="grid grid-cols-2 gap-4 rounded-xl border border-line bg-paper p-5 text-sm">
            <div>
              <dt className="text-ink-faint">Rent</dt>
              <dd className="mt-0.5 font-display text-xl text-ink">{formatPaise(preview.monthlyRentPaise)}</dd>
            </div>
            <div>
              <dt className="text-ink-faint">Deposit</dt>
              <dd className="mt-0.5 font-display text-xl text-ink">{formatPaise(preview.securityDepositPaise)}</dd>
            </div>
            <div className="col-span-2">
              <dt className="text-ink-faint">Starts</dt>
              <dd className="mt-0.5 text-ink">{formatDate(preview.startDate)}</dd>
            </div>
          </dl>
          <p className="text-sm text-ink-soft">
            Joining doesn&apos;t mean agreeing. You&apos;ll review every detail and can correct anything before you confirm.
          </p>
          {acceptError && <Alert tone="danger">{acceptError}</Alert>}
          {status === "authenticated" ? (
            <div className="space-y-3">
              <Button size="lg" className="w-full" loading={pending} onClick={() => void accept()}>
                Join as {ROLE_LABEL[preview.role].toLowerCase()}
              </Button>
              <p className="text-center text-xs text-ink-faint">Signed in as {user?.email}</p>
            </div>
          ) : (
            <div className="space-y-3">
              <ButtonLink href={loginHref} size="lg" className="w-full">
                Log in or sign up to join
              </ButtonLink>
              {preview.restrictedToEmail && (
                <p className="text-center text-xs text-ink-faint">Use the email address this invite was sent to.</p>
              )}
            </div>
          )}
          <p className="text-xs text-ink-faint">This link expires on {formatDate(preview.expiresAt)}.</p>
        </div>
      )}
    </AuthLayout>
  );
}
