# Rentora

[![CI](https://github.com/nitya098/Rentora/actions/workflows/ci.yml/badge.svg)](https://github.com/nitya098/Rentora/actions/workflows/ci.yml)

**A shared, tamper-evident record of a rental flat's condition, rent and deposit, so tenants and landlords settle move-out deductions with evidence instead of arguments.**

## The problem

In Indian cities, and Bengaluru in particular, tenants often lose a large part of their security deposit at move-out to deductions for painting, cleaning and "repairs", usually with no itemised proof. Landlords face the mirror problem: real damage they cannot prove was not there on day one. Neither side has a shared, trusted record of what the flat looked like when the tenancy started.

## What Rentora does

| Stage | Feature |
|---|---|
| Setup | Landlord and tenant both confirm the property, rent, deposit and dates |
| Agreement | Upload the rental agreement; AI extracts key terms and explains clauses with citations |
| Move-in | Guided room-by-room inspection with photos; both sides accept or dispute each item; report is locked |
| During the stay | Rent payments with receipts, a shared ledger, and repair tickets |
| Move-out | Same checklist again, with before/after photos side by side |
| Settlement | Itemised claims with evidence, counter-offers, agreed refund, and an evidence PDF if they disagree |

Rentora **records** the deposit but never holds it.

## Architecture

```
web/   Next.js 16 + TypeScript   (browser UI)
  │  HTTPS / JSON
  ▼
api/   Spring Boot 4.2 on Java 21 (modular monolith)
  │
  ├── PostgreSQL 17   (system of record, Flyway migrations)
  ├── Redis           (rate limits, short-lived codes)       — M1
  ├── S3-compatible   (inspection photos)                    — M3
  └── LLM provider    (agreement explainer, swappable)       — M8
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

Or run everything in containers: `docker compose --profile app up --build`.

### Useful URLs

| URL | What |
|---|---|
| http://localhost:3000 | Web app |
| http://localhost:8081/api/v1/meta | API name, version and environment |
| http://localhost:8081/actuator/health | API and database health |
| http://localhost:8025 | Mailpit inbox (emails sent by the app) |
| `localhost:5433` | Docker PostgreSQL (user, password and database: `rentora`) |

**Ports:** the API defaults to **8081** and Docker PostgreSQL is published on host port **5433**, so neither clashes with a natively installed PostgreSQL (5432) or another app on 8080. The defaults already match `docker-compose.yml`, so no environment variables are needed locally. To use different ports, set `PORT` and `DATABASE_URL` for the API and `NEXT_PUBLIC_API_URL` in `web/.env.local`.

### Tests

```bash
cd api && mvn test      # unit and web-layer tests, no Docker needed
cd api && mvn verify    # also integration tests against real Postgres (needs Docker)
cd web && npm run lint && npm run typecheck && npm run build
```

## Roadmap

| Milestone | Scope | Status |
|---|---|---|
| **M0** Foundation | Monorepo, Docker Compose, migrations, error handling, CI | 🔍 In review |
| **M1** Accounts | Email OTP login, sessions with refresh, rate limiting | ⏳ |
| **M2** Properties & tenancies | Properties, rooms, invites, two-party confirmation, audit log | |
| **M3** Move-in inspection | Checklist, conditions, hashed photo uploads | |
| **M4** Sign-off & report | Per-item accept/dispute, locked report, PDF, first deploy | |
| **M5** Rent & ledger | Razorpay test payments, webhooks, double-entry ledger | |
| **M6** Repairs & move-out | Repair tickets, before/after comparison | |
| **M7** Claims & settlement | Claim workflow, refund calculation, evidence PDF | |
| **M8** AI agreement explainer | Term extraction, cited explanations, evaluation set | |
| **M9** Production hardening | Security and load tests, monitoring, admin panel | |

## Repository layout

```
api/                 Spring Boot backend
web/                 Next.js frontend
docs/adr/            Architecture decision records
docker-compose.yml   Local services
.github/workflows/   CI
```
