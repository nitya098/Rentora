import Link from "next/link";
import type { ReactNode } from "react";
import { Logo } from "@/components/ui/logo";
import { TERMS_EFFECTIVE, TERMS_VERSION } from "@/lib/legal";
import { MAIN_ID } from "@/components/ui/skip-link";

/** Shared frame for the terms and privacy notice: readable measure, version and date up front. */
export function LegalPage({ eyebrow, title, intro, children }: { eyebrow: string; title: string; intro: ReactNode; children: ReactNode }) {
  return (
    <div className="flex flex-1 flex-col">
      <header className="border-b border-line">
        <div className="mx-auto flex w-full max-w-3xl items-center justify-between px-5 py-5 sm:px-8">
          <Logo />
          <nav aria-label="Legal" className="flex gap-5 text-sm text-ink-soft">
            <Link href="/privacy" className="hover:text-ink">Privacy</Link>
            <Link href="/terms" className="hover:text-ink">Terms</Link>
          </nav>
        </div>
      </header>
      <main id={MAIN_ID} tabIndex={-1} className="mx-auto w-full max-w-3xl px-5 py-12 sm:px-8">
        <p className="text-sm font-medium tracking-wide text-sage-700 uppercase">{eyebrow}</p>
        <h1 className="mt-2 text-[34px] leading-tight text-ink sm:text-[40px]">{title}</h1>
        <p className="mt-3 text-sm text-ink-faint">
          Version {TERMS_VERSION} · in force from {TERMS_EFFECTIVE}
        </p>
        <div className="mt-6 text-lg leading-relaxed text-ink-soft">{intro}</div>
        <div className="legal mt-10 space-y-10">{children}</div>
      </main>
    </div>
  );
}

export function Section({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section aria-labelledby={id} className="space-y-3 leading-relaxed text-ink-soft">
      <h2 id={id} className="text-2xl text-ink">
        {title}
      </h2>
      {children}
    </section>
  );
}
