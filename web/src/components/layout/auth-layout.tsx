import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/ui/logo";
import { MAIN_ID } from "@/components/ui/skip-link";

/** Split layout for login and onboarding: form on the left, a quiet promise on the right (desktop only). */
export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="grid flex-1 lg:grid-cols-[minmax(0,1fr)_minmax(0,0.9fr)]">
      <div className="flex flex-col px-6 py-8 sm:px-12">
        <header>
          <Logo />
        </header>
        <main id={MAIN_ID} tabIndex={-1} className="flex flex-1 items-center justify-center py-12 ">
          <div className="w-full max-w-sm">{children}</div>
        </main>
        <footer className="text-xs text-ink-faint">
          Rentora records your deposit. It never holds your money. ·{" "}
          <Link href="/privacy" className="underline-offset-2 hover:text-ink hover:underline">Privacy</Link> ·{" "}
          <Link href="/terms" className="underline-offset-2 hover:text-ink hover:underline">Terms</Link>
        </footer>
      </div>
      <aside className="relative hidden overflow-hidden border-l border-line bg-parchment lg:flex lg:flex-col lg:justify-end lg:p-14">
        <LedgerLines />
        <blockquote className="relative max-w-md">
          <p className="font-display text-3xl leading-snug text-ink">
            &ldquo;Both of us signed off on every wall and switch on day one. Move-out took ten minutes.&rdquo;
          </p>
          <footer className="mt-5 text-sm text-ink-soft">The kind of move-out Rentora is built for.</footer>
        </blockquote>
      </aside>
    </div>
  );
}

function LedgerLines() {
  return (
    <div aria-hidden="true" className="absolute inset-0">
      <div className="absolute inset-0 [mask-image:linear-gradient(to_bottom,black_45%,transparent_80%)] bg-[repeating-linear-gradient(to_bottom,transparent_0,transparent_39px,var(--color-line)_39px,var(--color-line)_40px)]" />
      <div className="absolute inset-y-0 left-14 w-px bg-sage-300/70" />
    </div>
  );
}
