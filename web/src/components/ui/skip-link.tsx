/**
 * The first thing a keyboard user reaches: jumps past the header to the page's main content. Hidden until
 * focused. Every layout's <main> has id="main-content" and tabIndex={-1} so it can take focus.
 */
export function SkipLink() {
  return (
    <a
      href="#main-content"
      className="sr-only z-50 rounded-lg bg-ink px-4 py-2.5 text-sm font-medium text-paper focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
    >
      Skip to main content
    </a>
  );
}

export const MAIN_ID = "main-content";
