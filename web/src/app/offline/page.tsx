import type { Metadata } from "next";
import { AuthLayout } from "@/components/layout/auth-layout";
import { OfflineNotice } from "./offline-notice";

export const metadata: Metadata = { title: "You're offline" };

/**
 * What the installed app shows when a page can't be loaded without a connection. The service worker keeps a copy
 * of this page and the app's static files, never pages or API responses with anyone's data.
 */
export default function OfflinePage() {
  return (
    <AuthLayout>
      <OfflineNotice />
    </AuthLayout>
  );
}
