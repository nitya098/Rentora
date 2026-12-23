import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type Overview = Api<"AdminOverview">;
export type Component = Api<"AdminComponent">;
export type SystemStatus = Api<"AdminSystemStatus">;
export type UserRow = Api<"AdminUserRow">;
export type UserPage = Api<"AdminUserPage">;
export type AdminAction = Api<"AdminActionRow">;

/** "PENDING_CONFIRMATION" → "Pending confirmation". */
export function statusLabel(status: string): string {
  const words = status.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}
