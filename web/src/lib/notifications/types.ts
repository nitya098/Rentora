import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type NotificationCategory = Api<"Category">;
/** `link`: a path inside the app, e.g. /app/tenancies/…/rent */
export type AppNotification = Api<"NotificationView">;
export type NotificationPage = Api<"NotificationPage">;
export type Preference = Api<"NotificationPreference">;

/** "2 min ago", "3 h ago", "yesterday", then the date. */
export function timeAgo(iso: string, now = Date.now()): string {
  const seconds = Math.max(0, Math.round((now - new Date(iso).getTime()) / 1000));
  if (seconds < 60) return "just now";
  if (seconds < 3600) return `${Math.floor(seconds / 60)} min ago`;
  if (seconds < 86_400) return `${Math.floor(seconds / 3600)} h ago`;
  if (seconds < 2 * 86_400) return "yesterday";
  return new Date(iso).toLocaleDateString("en-IN", { day: "numeric", month: "short" });
}

/** Only in-app paths are followed, never an absolute URL. */
export function safeLink(link: string | null): string | null {
  return link && link.startsWith("/") && !link.startsWith("//") ? link : null;
}
