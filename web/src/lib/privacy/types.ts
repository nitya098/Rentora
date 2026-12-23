import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. */
export type TenancyRef = Api<"AccountDeletionTenancyRef">;
/** What deleting the account would do now (GET /api/v1/me/delete). */
export type DeletionPreview = Api<"AccountDeletionPreview">;
