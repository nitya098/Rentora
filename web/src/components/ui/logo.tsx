import Link from "next/link";
import { cn } from "@/lib/cn";

/** Wordmark: a ledger-line seal and the name in the display serif. */
export function Logo({ href = "/", className }: { href?: string; className?: string }) {
  return (
    <Link href={href} className={cn("inline-flex items-center gap-2.5 text-ink", className)} aria-label="Rentora home">
      <svg viewBox="0 0 28 28" className="size-7" aria-hidden="true">
        <rect x="1" y="1" width="26" height="26" rx="7" fill="#16233a" />
        <path d="M8 10h12M8 14h12M8 18h7" stroke="#a9bfa9" strokeWidth="1.8" strokeLinecap="round" />
        <circle cx="19.5" cy="18" r="2.2" fill="#a9bfa9" />
      </svg>
      <span className="font-display text-[22px] leading-none tracking-tight">Rentora</span>
    </Link>
  );
}
