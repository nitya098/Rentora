"use client";

import { ButtonLink } from "@/components/ui/button";
import { useAuth } from "@/lib/auth/auth-context";

export function HeaderAction() {
  const { status } = useAuth();
  return status === "authenticated" ? (
    <ButtonLink href="/app" variant="secondary">
      Open Rentora
    </ButtonLink>
  ) : (
    <ButtonLink href="/login" variant="secondary">
      Log in
    </ButtonLink>
  );
}
