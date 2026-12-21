/**
 * Only allow same-site relative paths after login, so a crafted link like
 * /login?next=https://evil.example can't send users to another site.
 */
export function safeNextPath(next: string | null | undefined, fallback = "/app"): string {
  if (!next || !next.startsWith("/") || next.startsWith("//") || next.startsWith("/\\")) return fallback;
  return next;
}
