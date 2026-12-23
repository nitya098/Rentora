# Rentora

[![CI](https://github.com/nitya098/Rentora/actions/workflows/ci.yml/badge.svg)](https://github.com/nitya098/Rentora/actions/workflows/ci.yml)

**A shared, tamper-evident record of a rental flat's condition, rent and deposit, so tenants and landlords settle move-out deductions with evidence instead of arguments.**

## The problem

In Indian cities, and Bengaluru in particular, tenants often lose a large part of their security deposit at move-out to deductions for painting, cleaning and "repairs", usually with no itemised proof. Landlords face the mirror problem: real damage they cannot prove was not there on day one. Neither side has a shared, trusted record of what the flat looked like when the tenancy started.

## What Rentora does

| Stage | Feature |
|---|---|
| Setup | Landlord and tenant both confirm the property, rent, deposit and dates |
| Agreement | Upload the rental agreement; key terms and risky clauses explained in plain English, each cited and checked against the text, and compared with what both sides recorded |
| Move-in | Guided room-by-room inspection with photos; both sides accept or dispute each item; report is locked |
| During the stay | Rent payments (online or recorded) with receipts and reminders, a shared double-entry ledger, and repair tickets |
| Move-out | Same checklist again, with before/after photos side by side |
| Settlement | Itemised claims with evidence, counter-offers, agreed refund, and an evidence PDF if they disagree |
| Throughout | In-app notifications and email (with preferences); every PDF carries a code and QR anyone can use to check a copy is genuine |
| Your data | Download everything as a ZIP, delete your account (shared evidence stays, anonymised), recorded consent, photos stored without location metadata |

Rentora **records** the deposit but never holds it.

## Architecture

```
web/   Next.js 16 + TypeScript   (browser UI)
  │  HTTPS / JSON
  ▼
api/   Spring Boot 4.2 on Java 21 (modular monolith)
  │
  ├── PostgreSQL 17   (system of record, Flyway migrations)
  ├── Redis           (rate limits)
  ├── Photo storage   (local disk, or S3-compatible such as Cloudflare R2)
  └── LLM provider    (optional; any OpenAI-compatible API, e.g. Gemini)
```

Design decisions are recorded in [`docs/adr`](docs/adr).

## Running locally (Windows, macOS or Linux)

**Prerequisites:** Java 21, Maven 3.9+, Node.js 20.9+ and Docker Desktop.

```bash
# 1. Start Postgres, Redis and Mailpit
docker compose up -d

# 2. Start the API on http://localhost:8081
cd api
mvn spring-boot:run

# 3. In a second terminal, start the web app on http://localhost:3000
cd web
cp .env.example .env.local      # Windows (cmd): copy .env.example .env.local
npm install
npm run dev
```

Open http://localhost:3000. The page should say **API connected**.

Or run everything in containers: `docker compose --profile app up --build`.

### Using Java 21 without changing your global setup

The build refuses to run on anything older than Java 21 and says so clearly. If another JDK is your default, select Java 21 for the current terminal only:

```powershell
# PowerShell (adjust the path to where your JDK 21 is installed)
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version   # should print 21
```

```bash
# macOS / Linux
export JAVA_HOME=/path/to/jdk-21 && export PATH="$JAVA_HOME/bin:$PATH"
```

In IntelliJ IDEA, set **Project Structure → Project → SDK** to 21; that also only affects this project.

### Useful URLs

| URL | What |
|---|---|
| http://localhost:3000 | Web app |
| http://localhost:8081/api/v1/meta | API name, version and environment |
| http://localhost:8081/api/docs | API reference (Swagger UI); the OpenAPI description is at `/api/openapi.json` |
| http://localhost:8081/actuator/health | API and database health |
| http://localhost:8025 | Mailpit inbox (emails sent by the app) |
| `localhost:5433` | Docker PostgreSQL (user, password and database: `rentora`) |

**Ports:** the API defaults to **8081** and Docker PostgreSQL is published on host port **5433**, so neither clashes with a natively installed PostgreSQL (5432) or another app on 8080. The defaults already match `docker-compose.yml`, so no environment variables are needed locally. To use different ports, set `PORT` and `DATABASE_URL` for the API and `NEXT_PUBLIC_API_URL` in `web/.env.local`.

### Trying the login API (M1)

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

Design and security reasoning: [ADR 0004](docs/adr/0004-authentication.md).

### Tenancies, rooms and invites (M2)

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

Every tenancy endpoint returns `404` to non-members. Reasoning: [ADR 0005](docs/adr/0005-tenancy-confirmation-and-invites.md).

### Move-in inspection (M3)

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

Reasoning: [ADR 0006](docs/adr/0006-inspection-evidence.md).

### Review, sign-off and report (M4)

| Endpoint | Purpose |
|---|---|
| `PUT …/items/{itemId}/review` | Reviewer accepts, or disputes `{ "decision": "DISPUTED", "comment": "…" }` |
| `POST …/review/accept-remaining` | Accept every item not yet reviewed |
| `POST …/sign` | Sign once every item is reviewed; locks automatically when everyone has signed |
| `POST …/finalize` | Lock after the review deadline (non-signers recorded as "no response") |
| `POST …/amendments` | Append a dated correction to a locked record |
| `GET …/verify` | Recompute the record fingerprint and re-hash every stored photo |
| `GET …/report.pdf` | The report as a PDF (marked DRAFT until locked) |

While reviewing, a reviewer's photo uploads are stored as dispute evidence. Reasoning: [ADR 0007](docs/adr/0007-signoff-and-locking.md).

### Rent and ledger (M5)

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

### Repairs and move-out (M6)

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

Move-out items carry their move-in condition and photos (`baseline`) and a change (`WORSE`, `BETTER`, `SAME`, `CHANGED`, `NEW`). The move-out PDF lists everything worse than at move-in, with photos from both. Reasoning: [ADR 0010](docs/adr/0010-repairs-and-move-out.md).

### Deposit settlement (M7)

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

At agreement, deductions become charges and the deposit is set against everything owed, so the refund (or remaining balance) comes straight from the books. Settling ends the tenancy. Reasoning: [ADR 0011](docs/adr/0011-deposit-settlement.md).

Locally, online payments use a **simulated gateway** that signs results and webhooks exactly like Razorpay, so no account is needed. Every money event is a balanced, append-only double-entry journal entry. Reasoning: [ADR 0009](docs/adr/0009-rent-ledger-and-payments.md).

### Agreement explainer (M8)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/tenancies/{id}/agreement` | The agreement's clauses, the latest explanation, the comparison with Rentora's terms, and your questions |
| `POST …/agreement` (multipart `file`) | Upload a PDF (text PDFs up to 10 MB and 60 pages; scans and password-protected files are refused) |
| `POST …/agreement/text` | Or paste the text `{ title?, text }` |
| `DELETE …/agreement` | The uploader removes it (either party can replace it) |
| `POST …/agreement/analysis` | Explain it: summary, key terms, watch-outs and gaps, each citing clauses `[C3]` |
| `POST …/agreement/questions` | `{ question }`, answered only from the most relevant clauses |
| `GET …/agreement/file` | The original PDF |

A built-in reader (pattern rules, no network) always runs. With `RENTORA_AI_PROVIDER=OPENAI_COMPATIBLE`, an AI model's reading is added. Before the text leaves Rentora, ID numbers, phone numbers and emails are removed. Every quote and number the model gives is checked against the clause it cites, and anything that can't be confirmed is labelled as such. Measured on a labelled evaluation set: [docs/agreement-explainer.md](docs/agreement-explainer.md). Reasoning: [ADR 0012](docs/adr/0012-agreement-explainer.md).

### Production hardening (M9)

| Endpoint | Purpose |
|---|---|
| `GET /api/v1/admin/overview`, `/system`, `/users?query=`, `/actions` | Administrators: usage counts, system status, account search, administrator log |
| `POST /api/v1/admin/users/{id}/suspend` `{ reason }`, `/restore` | Suspend (ends every session, blocks login and tokens) or restore an account |
| `GET /actuator/prometheus` | Metrics, with `Authorization: Bearer $RENTORA_METRICS_TOKEN` |

- **Security:** every registered endpoint is checked in CI (anonymous → 401, outsiders → nothing), along with
  tampered tokens. Both apps send CSP and HSTS headers. CI fails on high-severity npm advisories, and Dependabot
  opens update PRs.
- **Monitoring:** Prometheus metrics for HTTP, the JVM, the connection pool, logins, webhooks, payments, AI usage
  and background jobs. Alerts and incident steps are in [docs/operations.md](docs/operations.md).
- **Admin panel** at `/app/admin`, for accounts listed in `RENTORA_ADMIN_EMAILS`. It shows no tenancy content.
- **Offline photos:** inspection photos are kept on the phone and uploaded in order once there's signal, even
  after a reload.
- **Load:** 0 errors up to 100 concurrent users on a 2-core VM (p95 370 ms, about 550 requests per second). The
  first run found a pool deadlock, which is now fixed ([docs/performance.md](docs/performance.md)).

Reasoning: [ADR 0013](docs/adr/0013-production-hardening.md).

### Notifications and verifiable documents (M10)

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

Reasoning: [ADR 0014](docs/adr/0014-outbox-notifications-verifiable-documents.md).

### Privacy and data rights (M11)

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

Public pages: `/privacy`, `/terms`. Reasoning: [ADR 0015](docs/adr/0015-privacy-and-account-lifecycle.md);
DPDP mapping and retention table: [docs/privacy.md](docs/privacy.md).

### API contract and accessibility (M12)

- **OpenAPI from the code:** springdoc generates an OpenAPI 3.1 description, corrected so it says exactly what
  the API sends:
  - unique schema names;
  - every response property required, `null` only where the record component is `@Nullable`;
  - named enums;
  - problem details as every operation's default response.

  It is committed as [`contract/openapi.json`](contract/openapi.json), and the reference page is at `/api/docs`.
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
cd api && mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true   # contract/openapi.json
cd web && npm run api:types                                                      # src/lib/api/schema.ts
```

Reasoning: [ADR 0016](docs/adr/0016-api-contract.md) (contract), [ADR 0017](docs/adr/0017-accessibility.md)
(accessibility).

### Design system

The web app uses the **Calm Ledger** theme: warm ivory paper, deep navy ink, muted sage accents, Fraunces for display type and Inter for UI text (both self-hosted via Fontsource). Tokens live in `web/src/app/globals.css`; shared components in `web/src/components/ui`.

### Configuration

Local defaults need no setup. A deployed environment must set at least:

| Variable | Purpose |
|---|---|
| `RENTORA_ENV` | Environment name, e.g. `staging`, `prod` |
| `RENTORA_JWT_SECRET` | 32+ random characters for signing access tokens |
| `RENTORA_OTP_PEPPER` | 32+ random characters for hashing login codes |
| `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` | PostgreSQL connection |
| `REDIS_URL` | Redis connection, e.g. `rediss://user:pass@host:port` |
| `MAIL_HOST`, `MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | SMTP for login emails |
| `RENTORA_CORS_ORIGINS` | Web app origin(s), comma-separated |
| `RENTORA_WEB_URL` | Public URL of the web app, used in invite emails |
| `RENTORA_STORAGE_SIGNING_KEY` | 32+ random characters for signing photo links |
| `RENTORA_REVIEW_PERIOD` | Time the other side has to review an inspection (default `7d`) |
| `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` | `true` for real SMTP providers |
| `SPRING_PROFILES_ACTIVE` | `prod` when deployed (JSON logs, proxy headers) |
| `RENTORA_STORAGE_TYPE` | `filesystem` (default, uses `RENTORA_STORAGE_ROOT`) or `s3` |
| `RENTORA_PAYMENTS_GATEWAY` | `SIMULATED` (local default), `RAZORPAY` or `DISABLED` (production default) |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | Razorpay test-mode keys and webhook secret (live keys are refused) |
| `RENTORA_AI_PROVIDER` | `NONE` (default: built-in reader only) or `OPENAI_COMPATIBLE` |
| `RENTORA_AI_API_KEY`, `RENTORA_AI_MODEL` | Required with an AI provider, e.g. a Google AI Studio key and a Gemini Flash model |
| `RENTORA_AI_BASE_URL`, `RENTORA_AI_PROVIDER_NAME` | Defaults to Gemini's OpenAI-compatible endpoint and "Google Gemini"; any `https` OpenAI-style API works |
| `RENTORA_ADMIN_EMAILS` | Comma-separated emails that can open the admin panel |
| `RENTORA_API_DOCS_ENABLED` | Serve the API reference (`/api/docs`) and description (`/api/openapi.json`); default `true` |
| `RENTORA_METRICS_TOKEN` | 32+ random characters; enables `/actuator/prometheus` for a scraper with this bearer token |
| `DATABASE_POOL_SIZE` | Database connections per API instance (default 10; stay within your plan's limit) |
| `RENTORA_JOBS_ENABLED` | Daily rent, repair and retention jobs, and payment reconciliation (default `true`) |
| `NEXT_PUBLIC_PRIVACY_CONTACT` | (web) Email shown on `/privacy` and `/terms` for data requests and grievances |
| `RENTORA_S3_ENDPOINT`, `RENTORA_S3_BUCKET`, `RENTORA_S3_ACCESS_KEY`, `RENTORA_S3_SECRET_KEY`, `RENTORA_S3_REGION` | S3-compatible storage, e.g. Cloudflare R2 (`region` = `auto`). Keep the bucket private |

The API **refuses to start** outside `local`, `test` and `docker` if the dev-only secrets are still in use. Never commit real values; keep them in your host's secret settings.

### Tests

```bash
cd api && mvn test      # unit and web-layer tests, no Docker needed
cd api && mvn verify    # also integration tests against real Postgres and Redis (needs Docker)
                        # set RENTORA_TEST_S3_ENDPOINT to also test the S3 adapter against an emulator
cd web && npm run api:check && npm run lint && npm run typecheck && npm test && npm run build
```

Browser tests and the load test run against the built API and web app (needs Postgres, Redis, Chrome, Python with `aiosmtpd`):

```bash
cd api && mvn -q package -DskipTests && cd ../web && npm run build && cd ..
e2e/support/start-stack.sh            # email catcher, stand-in AI, API on :8081, web on :3000
cd e2e && npm ci && npm test          # 11 specs incl. accessibility, about 4 minutes; screenshots in e2e/.run/screenshots
node ../load/run.mjs                  # staged load test; report in load/last-report.md
../e2e/support/stop-stack.sh
```

No Docker? Point the integration tests at running Postgres and Redis instead (use a throwaway database):

```powershell
$env:RENTORA_TEST_EXTERNAL = "true"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5433/rentora_test"
$env:REDIS_URL = "redis://localhost:6379"
cd api; mvn verify
```

## Roadmap

| Milestone | Scope | Status |
|---|---|---|
| **M0** Foundation | Monorepo, Docker Compose, migrations, error handling, CI | ✅ `v0.1` |
| **M1** Accounts | Email OTP login, sessions with refresh, rate limiting, login screens | ✅ `v0.2` |
| **M2** Properties & tenancies | Properties, rooms, invites, two-party confirmation, audit log | ✅ `v0.3` |
| **M3** Move-in inspection | Checklist, conditions, hashed photo uploads | ✅ `v0.4` |
| **M4** Sign-off & report | Per-item accept/dispute, locked report, PDF, deployment setup | ✅ `v1.0` |
| **M5** Rent & ledger | Razorpay test payments, webhooks, double-entry ledger, receipts, reminders | ✅ `v1.1` |
| **M6** Repairs & move-out | Repair tickets, notice to vacate, move-out inspection compared with move-in | ✅ `v1.2` |
| **M7** Claims & settlement | Deductions with evidence, negotiation, ledger posting, refund, statement PDF | ✅ `v1.3` |
| **M8** AI agreement explainer | Term extraction, cited and verified explanations, comparison with recorded terms, evaluation set | ✅ `v1.4` |
| **M9** Production hardening | Endpoint-inventory security tests, metrics, admin panel and suspension, offline photo queue, e2e and load tests in CI | ✅ `v1.5` |
| **M10** Notifications & trust | Transactional email outbox, in-app notifications and preferences, verifiable PDFs with QR codes and a public check page | ✅ `v1.6` |
| **M11** Privacy & data rights | Data export, account deletion by anonymisation, recorded consent, privacy notice and terms, photo metadata stripping, retention job | ✅ `v1.7` |
| **M12** API contract & quality | OpenAPI description generated from the code and checked against real responses, generated web types with a CI drift check, API reference page, axe accessibility audits and fixes, code clean-up | ✅ `v1.8` |
| **M13** Launch | One-click demo mode, verified production deployment, installable web app, final write-up | Planned `v2.0` |

## Deploying

Rentora runs on free tiers: Vercel (web), Render (API), Neon (Postgres), Upstash (Redis), Cloudflare R2 (photos) and any SMTP provider. Step-by-step guide: [docs/deploy.md](docs/deploy.md). Design: [ADR 0008](docs/adr/0008-deployment-topology.md).

## Repository layout

```
api/                 Spring Boot backend
web/                 Next.js frontend
contract/            openapi.json: the API contract, generated from the code (ADR 0016)
e2e/                 Browser tests (Puppeteer, axe-core) with their test stack
load/                Load test
docs/                Deployment, operations, performance, agreement-explainer evaluation
docs/adr/            Architecture decision records
docker-compose.yml   Local services
render.yaml          Render blueprint for the API
.github/workflows/   CI and E2E
```
