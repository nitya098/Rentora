import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Rentora",
  description:
    "A shared record of your rental's condition, rent and deposit, so move-out deductions are settled with evidence.",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="en" className="h-full antialiased">
      <body className="min-h-full flex flex-col">{children}</body>
    </html>
  );
}
