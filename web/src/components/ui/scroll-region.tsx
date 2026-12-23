import type { ReactNode } from "react";

/**
 * A horizontally scrollable area (wide tables on a phone). It can take keyboard focus, so people who don't
 * use a pointer can scroll it with the arrow keys, and it is named for screen readers.
 */
export function ScrollRegion({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div role="region" aria-label={label} tabIndex={0} className="overflow-x-auto focus-visible:outline-offset-[-2px]">
      {children}
    </div>
  );
}
