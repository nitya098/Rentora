# 16. An API contract generated from the code and checked against it

Date: 2026-12-23

## Status

Accepted

## Context

The web app's types for API responses were written by hand, file by file, "mirroring" the Java records. Nothing
checked that they matched. Generating the types in M12 showed they had already drifted:

- the web's lists of charge kinds, ledger entry kinds and ledger accounts were missing values the API sends;
- the ledger card had no label for the deductions account.

There was also no machine-readable description of the API for anyone else: a reviewer, a mobile client, a
partner.

A description is only worth generating from if it is accurate. Out of the box, springdoc got two things wrong
here:

- **Names.** Schemas were named by simple class name. Four nested view types (`PhotoView`, `ItemView`,
  `EventView`, `Actions`) exist in several modules, and each silently replaced the others.
- **Required and null.** Every property came out optional and non-null. That is the opposite of what Jackson
  sends: every record component, sometimes `null`.

## Decision

**Generate the OpenAPI 3.1 description from the running code** with springdoc, and correct it in one place,
`ContractSchemas`:

- **Unique, readable names.** Springdoc runs with fully qualified names; they are rewritten to
  `<Module><Name>` (`RepairViews.PhotoView` → `RepairPhotoView`). If two classes would still share a name, the
  description fails to build.
- **Required and nullable.** In a response, every record component is required. It may be `null` only if
  annotated JSpecify `@Nullable`; in a request body, `@Nullable` means optional.
- **Precise types.** Enums are named schemas. Maps keyed by an enum list their keys. Strings with fixed values
  say which (`@Schema(allowableValues = …)`).

Errors are documented once, as every operation's `default` response (RFC 9457 problem details). Operation ids
are `<controller><Method>`. Endpoints marked `@PublicEndpoint` carry no bearer requirement; every other one
does.

**Check the description against reality.** Every integration test response goes through `ContractCheck`:
- the endpoint and status code must be documented;
- binary bodies must have their documented media type;
- JSON bodies must match the schema: required properties present, `null` only where allowed, no undocumented
  properties, right types and enum values.

The first run found 4,398 mismatches. They were fixed by annotating 122 components `@Nullable` and documenting
201/202/204 and binary responses. The run now ends with zero. The two lists of public endpoints, the spec's
and `EndpointSecurityIT`'s, must agree.

**Commit the description as `contract/openapi.json`**, the single source for clients:
- **API side:** `OpenApiContractIT` fails if the file differs from what the code generates.
- **Web side:** `openapi-typescript` generates `web/src/lib/api/schema.ts` from the file, and
  `npm run api:check` in CI fails if it is stale.
- Each web module exposes the generated shapes under its own names (`Api<"RepairTicketDetail">`), so an API
  change surfaces as a TypeScript error where it matters.

**A reference page.** Swagger UI is at `/api/docs`, with the JSON at `/api/openapi.json`. Both are under `/api`,
so the web app's proxy serves them on its own origin too. The page has its own Content Security Policy: its own
scripts only, no inline script, no framing, and "try it out" off. The rest of the API keeps
`default-src 'none'`. `RENTORA_API_DOCS_ENABLED=false` turns both off.

## Consequences

- Changing a response or request means regenerating two files and committing them:
  - `mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true`
  - `npm run api:types`

  CI says which one is missing. The diff of `contract/openapi.json` shows reviewers exactly how the API changed.
- A new nullable field must be annotated, or `ContractCheck` fails the first test that sees a `null`.
- `ContractCheck` covers what the integration tests exercise. Fields that are never null in any test are
  described as non-null; the web's old hand-written types were used as a second opinion when the annotations
  were added.
- springdoc adds about 3 MB to the jar and around a second to startup. The description is generated once,
  on the first request.
