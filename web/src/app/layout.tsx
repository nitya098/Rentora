import type { Metadata, Viewport } from "next";
import "@fontsource-variable/inter";
import "@fontsource-variable/fraunces";
import "./globals.css";
import { SkipLink } from "@/components/ui/skip-link";
import { AuthProvider } from "@/lib/auth/auth-context";

export const metadata: Metadata = {
  title: {
    default: "Rentora — the record both sides trust",
    template: "%s · Rentora",
  },
  description:
    "A shared record of your rental's condition, rent and deposit, so move-out deductions are settled with evidence.",
};

export const viewport: Viewport = {
  themeColor: "#f8f5ee",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full antialiased">
      <body className="flex min-h-full flex-col">
        <SkipLink />
        <AuthProvider>{children}</AuthProvider>
      </body>
    </html>
  );
}
