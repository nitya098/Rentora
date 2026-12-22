import type { Metadata } from "next";
import { AuthLayout } from "@/components/layout/auth-layout";
import { Goodbye } from "./goodbye";

export const metadata: Metadata = { title: "Account deleted" };

export default function GoodbyePage() {
  return (
    <AuthLayout>
      <Goodbye />
    </AuthLayout>
  );
}
