import { Suspense } from "react";
import { RequireAuth } from "@/components/auth/require-auth";
import { AppShell } from "@/components/layout/app-shell";
import { PageSpinner } from "@/components/ui/spinner";

export default function SignedInLayout({ children }: LayoutProps<"/app">) {
  return (
    <Suspense fallback={<PageSpinner />}>
      <RequireAuth>
        <AppShell>{children}</AppShell>
      </RequireAuth>
    </Suspense>
  );
}
