# API guide

A tour of the REST API, area by area, in the order the features were built. The complete, exact reference is the
OpenAPI description, generated from the code: [`contract/openapi.json`](../contract/openapi.json), browsable at
`/api/docs` on any running API (locally http://localhost:8081/api/docs).

All endpoints are under `/api/v1`. Errors are RFC 9457 problem details. Signed-in calls send
`Authorization: Bearer <access token>`; the web app gets that token from the refresh-token cookie.

## Trying the login API (M1)

Login is passwordless: request a code, read it in Mailpit, then exchange it for tokens. In PowerShell:

```powershell
$api = "http://localhost:8081/api/v1"
Invoke-RestMethod -Method Post "$api/auth/otp/request" -ContentType "application/json" -Body '{"email":"asha@example.com"}'
# Open http://localhost:8025 and copy the 6-digit code from the email
$session = Invoke-RestMethod -Method Post "$api/auth/otp/verify" -ContentType "application/json" -Body '{"email":"asha@example.com","code":"123456"}'
Invoke-RestMethod "$api/me" -Headers @{ Authorization = "Bearer $($session.accessToken)" }
```

| Endpoint | Auth | Purpose |
|---|---|---|
| `POST /api/v1/auth/otp/request` | public | Email a 6-digit code. Always `202`, whether or not the account exists |
| `POST /api/v1/auth/otp/verify` | public | Exchange the code for an access token (body) and refresh token (HttpOnly cookie) |
| `POST /api/v1/auth/refresh` | cookie + `X-Rentora-Client: web` | Rotate the refresh token and get a new access token |
| `POST /api/v1/auth/logout` | cookie + `X-Rentora-Client: web` | Revoke this device's session |
| `GET` / `PATCH /api/v1/me` | Bearer | Read or update your profile |

Design and security reasoning: [ADR 0004](adr/0004-authentication.md).

## Tenancies, rooms and invites (M2)

| Endpoint | Purpose |
|---|---|
| `GET` / `POST /api/v1/tenancies` | List your tenancies / create one (property, terms, your role, room layout) |
| `GET /api/v1/tenancies/{id}` | Full detail: property, terms, version, members, pending invites, rooms |
| `PUT /api/v1/tenancies/{id}/terms` and `/property` | Edit before activation; bumps the version and asks others to re-confirm |
| `POST /api/v1/tenancies/{id}/confirm` | Confirm `{ "termsVersion": n }`; `409` if the details changed meanwhile |
| `POST /api/v1/tenancies/{id}/cancel` | Cancel before activation |
| `GET /api/v1/tenancies/{id}/activity` | Append-only audit trail |
| `POST` / `PATCH` / `DELETE …/rooms[/{roomId}]` and `…/rooms/{roomId}/items[/{itemId}]` | Edit the inspection checklist |
| `POST` / `DELETE /api/v1/tenancies/{id}/invites[/{inviteId}]` | Create or revoke an invite link |
| `GET /api/v1/invites/{token}` (public), `POST …/accept` | Preview and accept an invite |

Every tenancy endpoint returns `404` to non-members. Reasoning: [ADR 0005](adr/0005-tenancy-confirmation-and-invites.md).

## Move-in inspection (M3)

| Endpoint | Purpose |
|---|---|
| `GET` / `POST /api/v1/tenancies/{id}/inspections` | List inspections / start the move-in inspection (copies the room checklist) |
| `GET …/inspections/{inspectionId}` | Rooms, items, conditions, notes and photos (with signed links) |
| `PATCH …/items/{itemId}` | Record `{ "condition": "DAMAGED", "note": "…" }` |
| `POST …/items` | Add an item found during the walkthrough |
| `POST …/items/{itemId}/photos` (multipart `file`) | Upload a photo; the server fingerprints it (SHA-256) and stamps the time |
| `DELETE …/items/{itemId}/photos/{photoId}` | Uploader only, while in progress |
| `POST …/complete`, `POST …/reopen` | Finish the walkthrough (every item checked, notes on problems) or reopen it |
| `GET /api/v1/photos/{photoId}?expires=…&signature=…` | Photo bytes via an expiring signed link |

Reasoning: [ADR 0006](adr/0006-inspection-evidence.md).

## Review, sign-off and report (M4)

| Endpoint | Purpose |
|---|---|
| `PUT …/items/{itemId}/review` | Reviewer accepts, or disputes `{ "decision": "DISPUTED", "comment": "…" }` |
| `POST …/review/accept-remaining` | Accept every item not yet reviewed |
| `POST …/sign` | Sign once every item is reviewed; locks automatically when everyone has signed |
| `POST …/finalize` | Lock after the review deadline (non-signers recorded as "no response") |
| `POST …/amendments` | Append a dated correction to a locked record |
| `GET …/verify` | Recompute the record fingerprint and re-hash every stored photo |
| `GET …/report.pdf` | The report as a PDF (marked DRAFT until locked) |

While reviewing, a reviewer's photo uploads are stored as dispute evidence. Reasoning: [ADR 0007](adr/0007-signoff-and-locking.md).

## Rent and ledger (M5)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/tenancies/{id}/rent` | Totals, charges with paid/overdue state, payments, statement, trial balance (creates newly due charges) |
| `POST …/rent/orders` | Tenant starts an online payment `{ "amountPaise": n }`; returns what Razorpay Checkout needs |
| `POST …/rent/payments/{paymentId}/checkout` | Browser hands back the gateway payment ID and signature; verified, then credited |
| `POST …/rent/payments` | Record (landlord) or report (tenant) a payment made directly: cash, UPI, bank transfer… |
| `POST …/rent/payments/{paymentId}/confirm`, `/reject`, `/void` | Landlord decisions; reject and void need a reason |
| `GET …/rent/payments/{paymentId}/receipt.pdf` | The receipt (stamped VOID if voided) |
| `POST /api/v1/webhooks/razorpay` | Gateway webhook, authenticated by its HMAC signature |
| `POST /api/v1/payments/simulator/{orderId}` | Simulated checkout (local development only) |

## Repairs and move-out (M6)

| Endpoint | Purpose |
|---|---|
| `GET` / `POST /api/v1/tenancies/{id}/repairs` | List tickets (open first, with counts) / report one `{ title, description, category, urgency, roomName? }` |
| `GET …/repairs/{ticketId}` | Ticket with its full history and what the viewer can do next |
| `POST …/repairs/{ticketId}/comments`, `/photos` (multipart `file`) | Comment, or add a fingerprinted photo |
| `POST …/acknowledge`, `/start`, `/resolve` | Landlord; resolve can record `costPaise` and `costBorneBy` |
| `POST …/close`, `/reopen` | Tenant confirms the fix, or reopens with a reason |
| `POST …/cancel` | Reporter, before work starts |
| `GET /api/v1/tenancies/{id}/move-out` | Notice, last day, and whether the move-out inspection can start |
| `POST …/notice` `{ moveOutDate, note? }`, `POST …/notice/withdraw` | Give or withdraw notice; rent is adjusted to the last day |
| `POST …/inspections` `{ "type": "MOVE_OUT" }` | Start the move-out inspection (items copied from the locked move-in record) |

Move-out items carry their move-in condition and photos (`baseline`) and a change (`WORSE`, `BETTER`, `SAME`, `CHANGED`, `NEW`). The move-out PDF lists everything worse than at move-in, with photos from both. Reasoning: [ADR 0010](adr/0010-repairs-and-move-out.md).

## Deposit settlement (M7)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/tenancies/{id}/settlement` | The settlement (or whether it can start), with live or frozen totals, deductions with evidence, and history |
| `POST …/settlement` | Landlord starts it (after the move-out inspection is locked, or after the last day) |
| `POST …/settlement/claims`, `PUT` / `DELETE …/claims/{claimId}` | Draft deductions `{ kind, description, amountPaise, inspectionItemId?, repairTicketId? }` |
| `POST …/settlement/propose` | Send to the tenants (7 days to answer); with no deductions it's agreed at once |
| `POST …/claims/{claimId}/respond` | Tenant: `{ decision: ACCEPT }` or `{ decision: DISPUTE, reason, counterPaise? }` |
| `POST …/claims/{claimId}/revise`, `/withdraw` | Landlord lowers (meeting the counter-offer settles it) or withdraws |
| `POST …/settlement/finalize` | After the deadline: unanswered deductions are treated as accepted |
| `POST …/settlement/refund`, `/refund/confirm`, `/refund/not-received` | Landlord records the refund; a tenant confirms it or reports it missing |
| `GET …/settlement/statement.pdf` | Statement with totals, every deduction with evidence and both positions, history and fingerprint |

At agreement, deductions become charges and the deposit is set against everything owed, so the refund (or remaining balance) comes straight from the books. Settling ends the tenancy. Reasoning: [ADR 0011](adr/0011-deposit-settlement.md).

Locally, online payments use a **simulated gateway** that signs results and webhooks exactly like Razorpay, so no account is needed. Every money event is a balanced, append-only double-entry journal entry. Reasoning: [ADR 0009](adr/0009-rent-ledger-and-payments.md).

## Agreement explainer (M8)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/tenancies/{id}/agreement` | The agreement's clauses, the latest explanation, the comparison with Rentora's terms, and your questions |
| `POST …/agreement` (multipart `file`) | Upload a PDF (text PDFs up to 10 MB and 60 pages; scans and password-protected files are refused) |
| `POST …/agreement/text` | Or paste the text `{ title?, text }` |
| `DELETE …/agreement` | The uploader removes it (either party can replace it) |
| `POST …/agreement/analysis` | Explain it: summary, key terms, watch-outs and gaps, each citing clauses `[C3]` |
| `POST …/agreement/questions` | `{ question }`, answered only from the most relevant clauses |
| `GET …/agreement/file` | The original PDF |

A built-in reader (pattern rules, no network) always runs. With `RENTORA_AI_PROVIDER=OPENAI_COMPATIBLE`, an AI model's reading is added. Before the text leaves Rentora, ID numbers, phone numbers and emails are removed. Every quote and number the model gives is checked against the clause it cites, and anything that can't be confirmed is labelled as such. Measured on a labelled evaluation set: [docs/agreement-explainer.md](agreement-explainer.md). Reasoning: [ADR 0012](adr/0012-agreement-explainer.md).

## Production hardening (M9)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/admin/overview`, `/system`, `/users?query=`, `/actions` | Administrators: usage counts, system status, account search, administrator log |
| `POST /api/v1/admin/users/{id}/suspend` `{ reason }`, `/restore` | Suspend (ends every session, blocks login and tokens) or restore an account |
| `GET /actuator/prometheus` | Metrics, with `Authorization: Bearer $RENTORA_METRICS_TOKEN` |

- **Security:** every registered endpoint is checked in CI (anonymous → 401, outsiders → nothing), along with
  tampered tokens. Both apps send CSP and HSTS headers. CI fails on high-severity npm advisories, and Dependabot
  opens update PRs.
- **Monitoring:** Prometheus metrics for HTTP, the JVM, the connection pool, logins, webhooks, payments, AI usage
  and background jobs. Alerts and incident steps are in [docs/operations.md](operations.md).
- **Admin panel** at `/app/admin`, for accounts listed in `RENTORA_ADMIN_EMAILS`. It shows no tenancy content.
- **Offline photos:** inspection photos are kept on the phone and uploaded in order once there's signal, even
  after a reload.
- **Load:** 0 errors up to 100 concurrent users on a 2-core VM (p95 370 ms, about 550 requests per second). The
  first run found a pool deadlock, which is now fixed ([docs/performance.md](performance.md)).

Reasoning: [ADR 0013](adr/0013-production-hardening.md).

## Notifications and verifiable documents (M10)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/notifications?before=&unreadOnly=` | Your notifications, newest first (30 per page) |
| `GET /api/v1/notifications/unread-count` | For the bell |
| `POST /api/v1/notifications/{id}/read`, `/read-all` | Mark read |
| `GET`/`PUT /api/v1/me/notification-preferences` | Email on or off per category (account emails always on) |
| `GET /api/v1/verify/{code}` | **Public.** What Rentora issued under a document code: type, title, time, city and SHA-256; no personal details |

- **Reliable email:** every email is written to an outbox in the same transaction as the change it reports, and
  sent once that commits. A rolled-back change sends nothing, and a mail outage loses nothing. Retries back off
  from 30 s to 6 h. Login codes and invite links are wiped once sent.
- **Notifications:** the bell in the header shows the same updates as the emails, and each one opens the relevant
  page.
- **Verifiable PDFs:** reports, receipts and statements carry a code (also in the `X-Rentora-Document-Code`
  response header) and a QR code. At `/verify`, anyone can check a copy byte for byte; the fingerprint is computed
  in their browser, so the file is never uploaded.

Reasoning: [ADR 0014](adr/0014-outbox-notifications-verifiable-documents.md).

## Privacy and data rights (M11)

| Endpoint | Purpose |
|---|---|
| `POST /api/v1/me/terms {version}` | Accept the terms and privacy notice in force (`Terms.CURRENT_VERSION`) |
| `GET /api/v1/me/export` | ZIP of your data (`data.json`) and the photos you uploaded; 3 an hour |
| `GET /api/v1/me/delete` | What blocks deletion, and which drafts it would cancel |
| `POST /api/v1/me/delete/request` | Email a 6-digit confirmation code |
| `POST /api/v1/me/delete {code}` | Delete: anonymise the account, end every session |

- **Consent:** new users agree on the welcome step; anyone who hasn't accepted the current version sees a gate
  first. The version and time are stored.
- **Deletion keeps the evidence:** your email and name are erased and your own data (notifications, settings,
  questions, sessions) deleted. Shared tenancy records stay for the other party as "Deleted user", so their hashes
  still verify. Refused while a tenancy is being confirmed or active.
- **Photos without location:** EXIF/GPS, XMP and comments are stripped from JPEG, PNG and WebP uploads without
  re-encoding (sideways JPEGs are turned upright).
- **Retention:** a daily job deletes login code requests after a day, expired sessions after 30 days and
  notifications after a year.

Public pages: `/privacy`, `/terms`. Reasoning: [ADR 0015](adr/0015-privacy-and-account-lifecycle.md);
DPDP mapping and retention table: [docs/privacy.md](privacy.md).

## API contract and accessibility (M12)

- **OpenAPI from the code:** springdoc generates an OpenAPI 3.1 description, corrected so it says exactly what
  the API sends:
  - unique schema names;
  - every response property required, `null` only where the record component is `@Nullable`;
  - named enums;
  - problem details as every operation's default response.

  It is committed as [`contract/openapi.json`](../contract/openapi.json), and the reference page is at `/api/docs`.
- **Checked both ways:**
  - `OpenApiContractIT` fails when the committed description differs from the code.
  - Every integration-test response is validated against it (status, media type, required fields, nulls, extra
    fields).
  - The web app's types are generated from it (`web/src/lib/api/schema.ts`), and CI fails when they are stale.
- **Accessibility:** browser test 11 runs axe-core (WCAG 2.2 A/AA) on every main page and interactive state, at
  desktop and phone widths, and checks the skip link, focus visibility and the account menu from the keyboard.
- **Code health:** shared browser-test helpers, `WebLinks` in `common.web`, explicit notification links, no
  inline fully qualified class names.

**Changing the API:** change the code, then regenerate and commit both files. CI tells you if you forgot one.

```bash
cd api && mvn verify "-Dit.test=OpenApiContractIT" "-Drentora.openapi.update=true"   # contract/openapi.json (quoted for PowerShell)
cd web && npm run api:types                                                      # src/lib/api/schema.ts
```

Reasoning: [ADR 0016](adr/0016-api-contract.md) (contract), [ADR 0017](adr/0017-accessibility.md)
(accessibility).

## Demo sandboxes (M13)

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /api/v1/demo` | public | Whether the demo is on, and how long a sandbox lasts |
| `POST /api/v1/demo` `{ "role": "TENANT" }` | public + `X-Rentora-Client: web` | Create a seeded sandbox and sign in as the tenant or the landlord (sets the refresh cookie) |
| `POST /api/v1/demo/switch` | demo account + `X-Rentora-Client: web` | Sign in as the other side of the same sandbox |
| `DELETE /api/v1/demo` | demo account | Delete the sandbox now and clear the cookie |

`GET /api/v1/me` includes `demo: { role, expiresAt, otherName }` for sandbox accounts (`null` otherwise). Reasoning:
[ADR 0018](adr/0018-demo-sandboxes.md).
