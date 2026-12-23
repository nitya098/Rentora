# Rentora

[![CI](https://github.com/nitya098/Rentora/actions/workflows/ci.yml/badge.svg)](https://github.com/nitya098/Rentora/actions/workflows/ci.yml)
[![E2E](https://github.com/nitya098/Rentora/actions/workflows/e2e.yml/badge.svg)](https://github.com/nitya098/Rentora/actions/workflows/e2e.yml)

**A shared, tamper-evident record of a rental flat's condition, rent and deposit, so tenants and landlords settle
move-out deductions with evidence instead of arguments.**

Full-stack: Spring Boot 4 on Java 21, PostgreSQL, Redis and a Next.js 16 PWA. Built end to end as a portfolio project
over 14 milestones, with security, privacy, accessibility and operations treated as features.

![A demo tenancy in Rentora: the tenant's overview with the demo bar](docs/screenshots/tenancy-overview.png)

**Try it in one click:** every deployment can offer `/demo`, which creates a private, fictional tenancy with months of
history and signs you in as the tenant or the landlord. It sends nothing anywhere and deletes itself after two hours.
Locally: `docker compose --profile app up --build`, then open http://localhost:3000/demo.

## The problem

In Indian cities, and Bengaluru in particular, tenants routinely lose a large part of a security deposit that is often several
months' rent to deductions for painting, cleaning and "repairs", usually with no itemised proof. Landlords face
the mirror image: real damage they can't prove wasn't there on day one. Neither side has a record of the flat on the
day the tenancy started that the other side has agreed to.

## What Rentora does

| Stage | Feature |
|---|---|
| Setup | Landlord and tenant both confirm the property, rent, deposit and dates; any change needs both again |
| Agreement | Upload the rental agreement: key terms and risky clauses explained in plain English, each cited and checked against the text, and compared with what both sides recorded |
| Move-in | Guided room-by-room inspection with photos, also offline; the other side accepts or disputes each item; both sign and the record locks |
| During the stay | Rent paid online (Razorpay test mode) or recorded, with receipts and reminders, on a shared double-entry ledger; repair tickets with photos and costs |
| Move-out | The same checklist again, with move-in and move-out photos side by side and every change flagged |
| Settlement | Itemised deductions linked to evidence, counter-offers, the agreed refund posted to the books, and a statement PDF |
| Throughout | In-app and email notifications; every PDF carries a code and QR anyone can use to check a copy is genuine |
| Your data | Download everything as a ZIP, delete your account (shared evidence stays, anonymised), recorded consent, photos stored without location |

Rentora **records** the deposit; it never holds anyone's money.

| | |
|---|---|
| ![Landing page](docs/screenshots/landing.png) | ![The locked move-in record, with photos and the landlord's review](docs/screenshots/move-in-record.png) |
| **Landing page** | **Move-in record:** locked, signed by both, every photo fingerprinted |
| ![Rent: charges, payments and the double-entry books](docs/screenshots/rent-ledger.png) | ![The agreement explained, with clause citations](docs/screenshots/agreement-explainer.png) |
| **Rent:** charges, payments with receipts, books that must balance | **Agreement explainer:** every point cites a clause; terms compared with what both confirmed |
| ![A repair ticket with its history](docs/screenshots/repair-ticket.png) | ![The landlord's view on a phone](docs/screenshots/phone-landlord-rent.png) |
| **Repairs:** tickets, photos, costs and who bears them | **On a phone,** as the landlord, with a payment to confirm |

## Architecture

```mermaid
flowchart TB
    subgraph Client["Browser or installed PWA"]
        direction LR
        UI["Next.js 16 app · React 19 · Tailwind v4<br/>types generated from OpenAPI"]
        SW["Service worker<br/>build files + offline page only"]
        Q["Photo upload queue<br/>IndexedDB, works offline"]
    end

    NX["Vercel: Next.js server<br/>CSP and HSTS · proxies /api/* (one origin)"]

    subgraph API["Render: Spring Boot 4.2 on Java 21, a modular monolith"]
        direction TB
        SEC["Security: OTP sign-in · JWT + rotating refresh cookie<br/>membership check on every route · rate limits · suspension"]
        MOD["tenancy · inspection · rent + ledger · repair · move-out<br/>settlement · agreement · notify · privacy · admin · demo"]
        OUT["Transactional outbox"]
        JOBS["Scheduled jobs"]
        SEC --> MOD
        MOD --> OUT
        JOBS --> MOD
    end

    subgraph Data["Data"]
        direction LR
        PG[("PostgreSQL 17<br/>Flyway · append-only triggers")]
        RD[("Redis<br/>rate limits")]
        S3[("Cloudflare R2<br/>private photos, PDFs")]
    end

    subgraph Ext["External services"]
        direction LR
        SMTP["SMTP provider"]
        RZP["Razorpay, test mode"]
        LLM["LLM, optional<br/>OpenAI-compatible"]
    end

    UI --> NX --> SEC
    MOD --> PG
    MOD --> S3
    SEC --> RD
    OUT --> SMTP
    MOD <--> RZP
    MOD --> LLM
```

The API is a **modular monolith**: one deployable, one database, with packages per business area that talk through
services and events, never each other's tables. That fits a product with strong consistency needs (an inspection,
its photos and its ledger entries commit together) and a team of one, and leaves clean seams if a module ever needs to
move out ([ADR 0002](docs/adr/0002-modular-monolith.md)). The web app talks to one origin: in production, Next.js
proxies `/api/*` to the API, so the refresh-token cookie is first-party and CORS isn't involved
([ADR 0008](docs/adr/0008-deployment-topology.md)).

## Engineering highlights

- **Evidence that can't be quietly changed.** Photos are fingerprinted (SHA-256) and time-stamped by the server. A
  locked inspection is sealed with a hash over every item, photo, review and signature, and database triggers refuse
  any change to locked or append-only rows, even from the application. Corrections are dated amendments.
  [ADR 0006](docs/adr/0006-inspection-evidence.md), [0007](docs/adr/0007-signoff-and-locking.md)
- **Money as double-entry bookkeeping.** Every charge, payment, refund and deduction is a balanced journal entry;
  balances are derived, never stored, and the books are shown balancing. Razorpay webhooks are verified by HMAC,
  idempotent, and reconciled on a schedule. [ADR 0009](docs/adr/0009-rent-ledger-and-payments.md),
  [0011](docs/adr/0011-deposit-settlement.md)
- **Reliable side effects.** Emails are written to an outbox in the same transaction as the change they report, so
  a rolled-back change sends nothing and a mail outage loses nothing.
  [ADR 0014](docs/adr/0014-outbox-notifications-verifiable-documents.md)
- **Verifiable documents.** Every PDF carries a code and QR; `/verify` hashes a copy in the browser and compares it
  with what Rentora issued, without uploading it.
- **AI that has to show its work.** The agreement explainer redacts ID numbers, phones and emails before anything
  leaves, requires every point to cite a clause, checks every quote and number against that clause, and falls back
  to a built-in rule reader. Measured on a labelled evaluation set.
  [ADR 0012](docs/adr/0012-agreement-explainer.md), [results](docs/agreement-explainer.md)
- **Security tested as an inventory.** A test enumerates every registered endpoint and checks anonymous,
  outsider and tampered-token access against it, so a new endpoint can't ship unprotected. Passwordless OTP sign-in,
  short-lived JWTs, rotating refresh tokens, CSP and HSTS, signed photo links.
  [ADR 0004](docs/adr/0004-authentication.md), [0013](docs/adr/0013-production-hardening.md)
- **A contract that can't drift.** The OpenAPI description is generated from the code, committed, validated against
  every integration-test response, and the web app's types are generated from it; CI fails on any mismatch.
  [ADR 0016](docs/adr/0016-api-contract.md)
- **Privacy by design** (India's DPDP Act): consent records, self-service export and deletion by anonymisation,
  photo metadata stripped without re-encoding, a retention job. [ADR 0015](docs/adr/0015-privacy-and-account-lifecycle.md)
- **Accessible:** axe-core (WCAG 2.2 AA) audits every page and interactive state at desktop and phone widths, plus
  keyboard tests. [ADR 0017](docs/adr/0017-accessibility.md)
- **A safe public demo.** Per-visitor sandboxes isolated by database constraints and triggers, unable to send email
  or reach the payment or AI providers, deleted with their files when they expire.
  [ADR 0018](docs/adr/0018-demo-sandboxes.md)
- **Installable PWA** whose service worker caches build files and an offline page, but never a page or API
  response. [ADR 0019](docs/adr/0019-installable-pwa.md)

The reasoning behind these, and what was hard, is in the **[case study](docs/case-study.md)**.

## Tech stack

| Layer | Choices |
|---|---|
| API | Java 21, Spring Boot 4.2 (Web MVC, Security, Data JPA, JdbcClient, Validation, Actuator), Jackson 3, Flyway, Apache PDFBox, springdoc-openapi |
| Data | PostgreSQL 17 (triggers for append-only evidence), Redis 7, S3-compatible storage (Cloudflare R2) |
| Web | Next.js 16 (App Router, Turbopack), React 19, TypeScript, Tailwind CSS v4, openapi-typescript |
| Integrations | Razorpay (test mode), any SMTP provider, any OpenAI-compatible LLM (Gemini by default) |
| Testing | JUnit 5, Testcontainers, MockMvc, Vitest + Testing Library, Puppeteer, axe-core, a staged load test |
| Operations | Docker, Render blueprint, Vercel, Micrometer + Prometheus, JSON logs with request IDs, GitHub Actions, Dependabot |

## Quality

| Check | Where |
|---|---|
| API unit and integration tests against real PostgreSQL and Redis, with the contract validated on every response | `cd api && mvn verify` |
| Web lint, type check, unit tests, production build, `npm audit`, contract freshness | `cd web` (see [development guide](docs/development.md#tests)) |
| 13 browser specs: every user journey for both parties, the demo, the PWA, and accessibility | `e2e/` |
| Load test: 0 errors at 100 concurrent users, p95 370 ms on a 2-core VM | [docs/performance.md](docs/performance.md) |

All of it runs in GitHub Actions on every push ([ci.yml](.github/workflows/ci.yml), [e2e.yml](.github/workflows/e2e.yml)),
with the unit tests and web checks also on Windows. Every suite runs locally in PowerShell as well as bash
([development guide](docs/development.md#tests)).

## Getting started

**Prerequisites:** Java 21, Maven 3.9+, Node.js 20.9+ and Docker Desktop.

```bash
docker compose up -d                       # PostgreSQL, Redis, Mailpit
cd api && mvn spring-boot:run              # API on http://localhost:8081
cd web && cp .env.example .env.local && npm install && npm run dev   # web on http://localhost:3000
```

Log in with any email; the code arrives in Mailpit at http://localhost:8025. Or run the whole stack in containers,
demo included: `docker compose --profile app up --build`.

More in the **[development guide](docs/development.md)**: Java 21 setup, useful URLs, running every test suite.

## Deploying

Rentora runs on free tiers: Vercel (web), Render (API, from [`render.yaml`](render.yaml)), Neon (PostgreSQL), Upstash
(Redis), Cloudflare R2 (photos) and any SMTP provider. **[docs/deploy.md](docs/deploy.md)** walks through it in
about an hour, with a smoke-test checklist.

## Documentation

| Document | What's in it |
|---|---|
| [Case study](docs/case-study.md) | The problem, the decisions that shaped Rentora, and what was hard |
| [Development guide](docs/development.md) | Running locally, tests, changing the API, the design system |
| [API guide](docs/api-guide.md) | Every endpoint, area by area; the exact reference is [`contract/openapi.json`](contract/openapi.json) and `/api/docs` |
| [Configuration](docs/configuration.md) | Every environment variable, with defaults |
| [Deployment](docs/deploy.md) | Free-tier deployment and smoke test |
| [Operations](docs/operations.md) | Metrics, alerts, incidents, secret rotation, backups |
| [Privacy](docs/privacy.md) | DPDP mapping, data inventory, retention |
| [Agreement explainer](docs/agreement-explainer.md) | How explanations are verified, and how they score |
| [Performance](docs/performance.md) | Load test method and results |
| [Architecture decisions](docs/adr) | 19 ADRs, one per significant decision |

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
| **M12** API contract & quality | OpenAPI generated from the code and enforced both ways, generated web types, accessibility audits and fixes | ✅ `v1.8` |
| **M13** Launch | One-click demo in isolated sandboxes, installable PWA, deployment review and configuration reference, portfolio documentation | ✅ `v2.0` |
