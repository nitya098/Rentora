import type { Metadata } from "next";
import { Suspense } from "react";
import { AuthLayout } from "@/components/layout/auth-layout";
import { PageSpinner } from "@/components/ui/spinner";
import { LoginFlow } from "./login-flow";

export const metadata: Metadata = { title: "Log in" };

export default function LoginPage() {
  return (
    <AuthLayout>
      <Suspense fallback={<PageSpinner />}>
        <LoginFlow />
      </Suspense>
    </AuthLayout>
  );
}
