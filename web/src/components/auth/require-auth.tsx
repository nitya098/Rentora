"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, type ReactNode } from "react";
import { Button } from "@/components/ui/button";
import { PageSpinner } from "@/components/ui/spinner";
import { useAuth } from "@/lib/auth/auth-context";

/**
 * Client-side gate for signed-in pages. It only decides what to render; the API enforces access on
 * every request regardless.
 */
export function RequireAuth({ children }: { children: ReactNode }) {
  const { status, retry } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (status === "anonymous") router.replace(`/login?next=${encodeURIComponent(pathname)}`);
  }, [status, pathname, router]);

  if (status === "unreachable") {
    return (
      <div className="mx-auto flex max-w-md flex-1 flex-col items-center justify-center px-6 py-24 text-center" role="alert">
        <h1 className="font-display text-2xl text-ink">Can&apos;t reach Rentora</h1>
        <p className="mt-2 text-ink-soft">
          Check your connection. This page tries again by itself when you&apos;re back online.
        </p>
        <Button className="mt-6" onClick={retry}>
          Try again
        </Button>
      </div>
    );
  }
  if (status !== "authenticated") return <PageSpinner />;
  return <>{children}</>;
}
