import type { Metadata } from "next";
import { Suspense } from "react";
import { PageSpinner } from "@/components/ui/spinner";
import { VerifyResult } from "@/components/verify/verify-view";

export const metadata: Metadata = { title: "Verify a document", robots: { index: false } };

export default function VerifyCodePage() {
  return (
    <Suspense fallback={<PageSpinner label="Looking up the code" />}>
      <VerifyResult />
    </Suspense>
  );
}
