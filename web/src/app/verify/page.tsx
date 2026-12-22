import type { Metadata } from "next";
import { VerifyStart } from "@/components/verify/verify-view";

export const metadata: Metadata = { title: "Verify a document" };

export default function VerifyPage() {
  return <VerifyStart />;
}
