import type { Metadata } from "next";
import { Suspense } from "react";
import { RequireAuth } from "@/components/auth/require-auth";
import { AuthLayout } from "@/components/layout/auth-layout";
import { PageSpinner } from "@/components/ui/spinner";
import { WelcomeForm } from "./welcome-form";

export const metadata: Metadata = { title: "Welcome" };

export default function WelcomePage() {
  return (
    <AuthLayout>
      <Suspense fallback={<PageSpinner />}>
        <RequireAuth>
          <WelcomeForm />
        </RequireAuth>
      </Suspense>
    </AuthLayout>
  );
}
