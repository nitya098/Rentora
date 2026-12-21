"use client";

import { PageHeader } from "@/components/layout/app-shell";
import { Card } from "@/components/ui/card";
import { useAuth } from "@/lib/auth/auth-context";

const STEPS = [
  {
    title: "Record the flat on day one",
    body: "Walk through each room together, photograph its condition and sign off item by item.",
  },
  {
    title: "Keep rent and repairs in one place",
    body: "Every payment, receipt and repair request lands on a shared timeline both of you can see.",
  },
  {
    title: "Settle the deposit with evidence",
    body: "At move-out, compare before and after photos and agree each deduction line by line.",
  },
];

export default function HomePage() {
  const { user } = useAuth();
  const firstName = user?.displayName?.split(" ")[0];
  return (
    <>
      <PageHeader
        eyebrow="Home"
        title={firstName ? `Good to see you, ${firstName}` : "Welcome to Rentora"}
        description="Rentora keeps one record of your rental that you and the other party both agree on."
      />
      <ol className="grid gap-4 md:grid-cols-3">
        {STEPS.map((step, i) => (
          <li key={step.title}>
            <Card className="h-full p-6">
              <span className="font-display text-3xl text-sage-500">{String(i + 1).padStart(2, "0")}</span>
              <h2 className="mt-4 text-xl text-ink">{step.title}</h2>
              <p className="mt-2 text-sm leading-relaxed text-ink-soft">{step.body}</p>
            </Card>
          </li>
        ))}
      </ol>
    </>
  );
}
