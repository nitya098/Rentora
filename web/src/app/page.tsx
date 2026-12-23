import Link from "next/link";
import { Badge } from "@/components/ui/alert";
import { ButtonLink } from "@/components/ui/button";
import { Logo } from "@/components/ui/logo";
import { HeaderAction } from "./header-action";
import { MAIN_ID } from "@/components/ui/skip-link";
import { API_URL } from "@/lib/api";

const FEATURES = [
  {
    title: "A move-in record both sides sign",
    body: "Room-by-room checklist with photos. Each item is accepted or disputed, then locked with a timestamp.",
  },
  {
    title: "Rent and repairs on one ledger",
    body: "Receipts, payments and repair requests on a shared timeline, so nothing depends on memory.",
  },
  {
    title: "Deductions with evidence, not arguments",
    body: "Before and after photos side by side. Every claim needs proof; every rupee is accounted for.",
  },
];

export default function LandingPage() {
  return (
    <div className="flex flex-1 flex-col">
      <header className="mx-auto flex h-20 w-full max-w-6xl items-center justify-between px-5 sm:px-8">
        <Logo />
        <HeaderAction />
      </header>

      <main id={MAIN_ID} tabIndex={-1} className="flex-1">
        <section className="mx-auto grid w-full max-w-6xl items-center gap-14 px-5 pt-10 pb-20 sm:px-8 lg:grid-cols-[1.1fr_0.9fr] lg:pt-20">
          <div>
            <Badge tone="success">For tenants and landlords in India</Badge>
            <h1 className="mt-6 text-[44px] leading-[1.05] text-ink sm:text-6xl">
              Get your deposit back. <span className="text-sage-600 italic">Fairly.</span>
            </h1>
            <p className="mt-6 max-w-xl text-lg leading-relaxed text-ink-soft">
              Rentora is the shared record of your flat&apos;s condition, rent and deposit. Agree on day one, so
              move-out is a ten-minute conversation instead of a dispute.
            </p>
            <div className="mt-9 flex flex-wrap gap-3">
              <ButtonLink href="/login" size="lg">
                Start your move-in record
              </ButtonLink>
              <ButtonLink href="/demo" size="lg" variant="secondary">
                Try the demo
              </ButtonLink>
            </div>
            <p className="mt-5 text-sm text-ink-faint">
              Free to use. Rentora never holds your money. The demo needs no sign-up.
            </p>
          </div>
          <InspectionPreview />
        </section>

        <section id="how-it-works" className="border-t border-line bg-paper/60">
          <div className="mx-auto w-full max-w-6xl px-5 py-20 sm:px-8">
            <h2 className="max-w-2xl text-3xl leading-tight text-ink sm:text-4xl">
              One record, agreed by both sides, from the first day to the last.
            </h2>
            <div className="mt-12 grid gap-10 md:grid-cols-3">
              {FEATURES.map((feature, i) => (
                <div key={feature.title} className="border-t border-line-strong pt-6">
                  <span className="font-display text-sm text-sage-600">0{i + 1}</span>
                  <h3 className="mt-3 text-xl text-ink">{feature.title}</h3>
                  <p className="mt-2 leading-relaxed text-ink-soft">{feature.body}</p>
                </div>
              ))}
            </div>
          </div>
        </section>
      </main>

      <footer className="border-t border-line">
        <div className="mx-auto flex w-full max-w-6xl flex-wrap items-center justify-between gap-4 px-5 py-8 text-sm text-ink-faint sm:px-8">
          <span>© Rentora</span>
          <span>Rentora is not a legal service and does not hold deposits.</span>
          <nav aria-label="Legal" className="flex gap-5">
            <Link href="/privacy" className="hover:text-ink">Privacy</Link>
            <Link href="/terms" className="hover:text-ink">Terms</Link>
            <Link href="/verify" className="hover:text-ink">Verify a document</Link>
            {/* Served by the API (same origin behind the web app's /api proxy). */}
            <a href={`${API_URL}/api/docs`} className="hover:text-ink">API reference</a>
          </nav>
        </div>
      </footer>
    </div>
  );
}

/** Static illustration of a signed inspection item, built from real UI components. */
function InspectionPreview() {
  return (
    <div className="relative mx-auto w-full max-w-md" aria-hidden="true">
      <div className="absolute -inset-4 -z-10 rotate-2 rounded-3xl bg-parchment" />
      <div className="rounded-2xl border border-line bg-paper p-6 shadow-[0_24px_60px_rgb(22_35_58/0.10)]">
        <div className="flex items-center justify-between">
          <p className="text-xs font-medium tracking-wide text-ink-faint uppercase">Move-in · Bedroom 1</p>
          <Badge tone="success">Both signed</Badge>
        </div>
        <ul className="mt-5 divide-y divide-line">
          {[
            ["Walls", "Small stain near window", "Accepted"],
            ["Wardrobe", "Good condition", "Accepted"],
            ["Ceiling fan", "Wobbles at high speed", "Accepted"],
            ["Window latch", "Missing", "Disputed"],
          ].map(([item, note, state]) => (
            <li key={item} className="flex items-center justify-between gap-4 py-3">
              <div>
                <p className="text-sm font-medium text-ink">{item}</p>
                <p className="text-sm text-ink-soft">{note}</p>
              </div>
              <Badge tone={state === "Disputed" ? "warning" : "neutral"}>{state}</Badge>
            </li>
          ))}
        </ul>
        <div className="mt-4 flex items-center gap-3 rounded-lg bg-sage-50 px-3.5 py-2.5 text-xs text-sage-900">
          <span className="size-1.5 rounded-full bg-sage-600" />
          Locked 12 Jan 2027, 18:42 · 14 photos fingerprinted
        </div>
      </div>
    </div>
  );
}
