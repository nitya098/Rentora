import type { Metadata } from "next";
import { VerifyResult } from "@/components/verify/verify-view";

export const metadata: Metadata = { title: "Verify a document", robots: { index: false } };

export default async function VerifyCodePage({ params }: { params: Promise<{ code: string }> }) {
  const { code } = await params;
  return <VerifyResult code={code} />;
}
