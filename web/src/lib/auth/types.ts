import type { Api } from "@/lib/api/types";

/** Generated from the API contract; see lib/api/types.ts. `admin`: can open the admin panel. */
export type User = Api<"UserResponse">;
export type Session = Api<"AuthSessionResponse">;
