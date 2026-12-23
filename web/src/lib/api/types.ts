/**
 * The API's types, generated from the contract (contract/openapi.json, itself generated from the API's code and
 * checked against its real responses). Feature modules re-export these under the names the UI uses, e.g.
 * `export type TicketDetail = Api<"RepairTicketDetail">`, so a change to the API shows up as a type error here.
 *
 * Regenerate after an API change: `npm run api:types`. CI fails if this is stale (`npm run api:check`).
 */
import type { components } from "./schema";

export type Schemas = components["schemas"];

/** One schema from the contract, by name. */
export type Api<Name extends keyof Schemas> = Schemas[Name];

