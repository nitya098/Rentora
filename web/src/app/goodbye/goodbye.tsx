"use client";

import { useEffect } from "react";
import { ButtonLink } from "@/components/ui/button";
import { useAuth } from "@/lib/auth/auth-context";

/**
 * Where the app goes after an account is deleted. Signing out happens here, outside the signed-in pages, so
 * their "not signed in, go to login" redirect doesn't race this page.
 */
export function Goodbye() {
  const { status, signOut } = useAuth();

  useEffect(() => {
    if (status === "authenticated") signOut().catch(() => undefined); // the sessions are already gone server-side
  }, [status, signOut]);

  return (
    <div className="space-y-6">
      <div>
        <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">Account deleted</p>
        <h1 className="mt-2 text-[34px] leading-tight text-ink">Your account has been deleted</h1>
        <p className="mt-3 leading-relaxed text-ink-soft">
          Your email address, name, notifications and settings have been erased, and every session has been signed
          out. Records you shared in a tenancy stay for the other party, shown as &ldquo;Deleted user&rdquo;. We have
          emailed you a confirmation.
        </p>
        <p className="mt-3 leading-relaxed text-ink-soft">You can create a new account with the same email at any time.</p>
      </div>
      <ButtonLink href="/" variant="secondary">
        Back to Rentora
      </ButtonLink>
    </div>
  );
}
