import type { Metadata } from "next";
import { Suspense } from "react";
import { PageSpinner } from "@/components/ui/spinner";
import { InviteView } from "./invite-view";

export const metadata: Metadata = { title: "Invitation" };

export default function InvitePage() {
  return (
    <Suspense fallback={<PageSpinner label="Loading invite" />}>
      <InviteView />
    </Suspense>
  );
}
