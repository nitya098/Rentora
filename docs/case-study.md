# Case study: Rentora

*A shared, tamper-evident record for rental deposits. Designed and built end to end by Nitya Shree R (MTech CSE,
IIIT Bangalore), from an empty repository to a deployable, documented product in 14 milestones.*

## The problem

In Bengaluru, a security deposit is often several months' rent. At move-out, a large share of it routinely
disappears into deductions for painting, cleaning and repairs, with no itemised proof. The landlord's side is the
mirror image: damage that is real, but that they can't prove wasn't there when the tenant moved in.

Both problems have one root cause: **there is no record of the flat on day one that both sides agreed to.** Photos
on one person's phone don't help, because the other side never accepted them, and nothing shows they weren't taken
later. WhatsApp threads about rent and repairs scatter the rest of the story.

So the product goal was narrow and concrete: make the move-out conversation short because the evidence is already
agreed. Everything in Rentora serves one of three needs:

1. **A record both sides accept.** Each side confirms the terms; the tenant records the flat room by room with photos;
   the landlord accepts or disputes each item; both sign; it locks.
2. **A record nobody can quietly change later**, including the operator of the service.
3. **Money that adds up:** rent, repairs and deductions on one shared ledger, so the refund falls out of the books
   instead of being negotiated from memory.

## Shaping decisions

### A modular monolith, not microservices

One Spring Boot application, one PostgreSQL database, with a package per business area (tenancy, inspection, rent,
repair, settlement, agreement, notify, privacy, admin, demo). Modules use each other's services and events, never
each other's tables.

The deciding factor was consistency: locking an inspection writes the items, the photos' fingerprints, the
signatures, the audit trail and an outbox email, and that has to commit or fail as one. Splitting those across
services would have meant sagas for what is naturally one transaction. A modular monolith also deploys to a single
free-tier instance, which is what a pilot can afford. ([ADR 0002](adr/0002-modular-monolith.md))

### Evidence the database itself protects

A record is only evidence if it can't be edited afterwards. Rentora makes that a property of the database, not a
promise of the application:

- Photos are hashed (SHA-256) on upload and stamped with the **server's** time, never the client's.
- Locking an inspection computes a fingerprint over every item, photo, review and signature. **Verify integrity**
  recomputes it and re-hashes every stored photo.
- PostgreSQL triggers make audit events, ledger lines, issued documents and locked inspections append-only. Even a
  bug in the API, or an operator with database access going through the app, can't change them. Corrections are
  dated amendments next to the original.

Every PDF Rentora issues carries a code and a QR code. Anyone holding a copy can open `/verify`, choose the file, and
the browser hashes it locally and compares it with the hash Rentora recorded when it issued that document. The file
never leaves their device. ([ADR 0006](adr/0006-inspection-evidence.md), [0007](adr/0007-signoff-and-locking.md),
[0014](adr/0014-outbox-notifications-verifiable-documents.md))

### Double-entry bookkeeping for a deposit

Rent apps usually store "amount due" and update it. Rentora records every charge, payment, refund and deduction as a
balanced journal entry, append-only, and derives everything else (what's due, what's overdue, the deposit held,
what's owed back) from the journal. The app shows the trial balance balancing.

That made the hardest feature, deposit settlement, almost mechanical: once both sides agree on the deductions, they
become charges, the deposit is set against everything owed, and the refund is simply the balance. Online payments
go through Razorpay (test mode) with HMAC-verified, idempotent webhooks and a reconciler that catches anything a
webhook missed. Tenants and landlords can also record payments made outside the app; the other side confirms them.
([ADR 0009](adr/0009-rent-ledger-and-payments.md), [0011](adr/0011-deposit-settlement.md))

### Passwordless, and sessions designed for a browser

Sign-in is a six-digit code by email: no passwords to leak, and the email address is the identity both parties
already share. Access tokens are short-lived JWTs held only in memory; the refresh token is an HttpOnly cookie that
rotates on every use; presenting a retired token revokes the whole session family. In production the Next.js server proxies `/api`,
so the browser only ever talks to one origin: the cookie is first-party and CORS never comes into it.
([ADR 0004](adr/0004-authentication.md), [0008](adr/0008-deployment-topology.md))

### An AI feature that has to prove every claim

Rental agreements are long, legalistic and full of terms that matter at move-out (lock-in, notice, painting charges).
The explainer turns them into plain English, but an LLM inventing a notice period would be worse than no
explanation. So the design treats the model as an untrusted witness:

- ID numbers, phone numbers and emails are redacted before any text leaves Rentora.
- The model must cite a clause for every point. Rentora checks that each quote appears in the cited clause and that
  every number (₹ amounts, days, months, dates) is actually stated there. Anything that fails is labelled
  "not confirmed", never shown as fact.
- A deterministic rule reader always runs, so the feature works with no AI provider at all, and is the fallback
  when the provider is slow, down or over quota.
- Quality is measured, not asserted: a labelled evaluation set (development and held-out agreements) runs on every
  build. The rule reader scores 94.3% term accuracy on the held-out set with **zero wrong or invented values**, and
  the build fails if that ever regresses. ([ADR 0012](adr/0012-agreement-explainer.md),
  [results](agreement-explainer.md))

### Side effects that can't get lost

Emails (login codes, invites, rent reminders, repair updates) are written to an outbox table in the same transaction
as the change they report, and a dispatcher sends them after commit with exponential back-off. A rolled-back change
sends nothing; an SMTP outage only delays mail. Secrets inside emails (codes, invite links) are wiped once sent.

### Contract-first between the two apps, after the fact

By M12 the API had grown to over a hundred operations, and the web app's hand-written types had started to drift.
Instead of writing a spec by hand, the OpenAPI description is generated from the code, then corrected so it states
exactly what the API sends (required fields, which can be `null`, named enums), and committed. Then it's enforced
both ways: every integration-test response is validated against it, a test fails if the code and the committed file
differ, and the web app's TypeScript types are generated from it, with CI failing if they're stale.
([ADR 0016](adr/0016-api-contract.md))

## The launch milestone: a demo that is safe by construction

A two-sided product is hard to evaluate alone: to see Rentora properly you need two accounts and an hour of setup.
The demo had to be one click, show a lived-in tenancy, and be unable to leak or touch anything real.

A shared demo account fails all three, so each visitor gets a **sandbox**: two fictional accounts and a tenancy
seeded through the normal services (a locked move-in with photos, four months of rent, repairs, an explained
agreement). The visitor can switch between tenant and landlord, and it all deletes itself after two hours.

The interesting part is the isolation, done in two layers:

- **Application guards** on every way out: sandbox emails use the reserved `.invalid` domain so nothing can be
  delivered; invites, online payments, the AI provider and account deletion are refused; admin statistics leave
  sandboxes out.
- **Database rules** that hold even if a future code path forgets a guard: a check constraint ties sandbox accounts
  to the demo domain; a trigger assigns every tenancy to its creator's world; another refuses any membership that
  crosses between a sandbox and real data. Since everything a user can see hangs off membership, that single rule is
  the isolation.

Deleting a sandbox ran straight into the evidence protections above: inspections, ledger lines and audit events
can't be deleted. Rather than weaken that, the guard functions allow a delete only when the transaction has set a
purge flag **and** the row belongs to a sandbox tenancy. Real evidence stays undeletable even by the purge, and a
test proves it. Another test snapshots the row count of every table, creates and deletes a sandbox, and requires
every count to be back exactly where it was, so a table added later that the purge forgets fails CI.
([ADR 0018](adr/0018-demo-sandboxes.md))

The same milestone made the web app an installable PWA, with a deliberate limit: the service worker caches build
files and an offline page, and never a page or an API response, because every response in Rentora is someone's
private, shared record. ([ADR 0019](adr/0019-installable-pwa.md))

## What was hard

**A deadlock that only appeared under load.** The first load test failed one request exactly every 30 seconds at 50
users. The cause was a `synchronized` cache refresh on Java 21 virtual threads: requests waiting on the monitor
pinned both carrier threads, while the refreshing request waited for a database connection held by requests that
could no longer run. Each stall lasted until the pool's 30-second timeout. Replacing it with a `tryLock` (one
refresher, everyone else uses the current value) fixed it: 0 errors up to 100 concurrent users, p95 370 ms on a
2-core VM. ([performance.md](performance.md))

**Offline inspections.** Inspections happen in empty flats with bad signal. Photos are compressed in the browser,
queued in IndexedDB with their item, and uploaded in order when the connection returns, surviving reloads. The
server still stamps the time it receives them, which is the honest choice for evidence, and the UI says so.

**Deleting an account without destroying the other party's evidence.** DPDP gives users the right to erasure, but a
move-in record belongs to two people. Deletion anonymises the account (name and email erased, own data deleted)
while shared records stay, attributed to "Deleted user", and their hashes still verify.
([ADR 0015](adr/0015-privacy-and-account-lifecycle.md))

**Accessibility as a test, not a review.** axe-core runs on every page and interactive state at desktop and phone
widths. The first audit found real problems (caption text at 4.1:1 contrast, an account button named only by
initials on phones); this milestone's
audit of the demo found clause buttons whose accessible name didn't contain their visible label. Each is now a
regression test. ([ADR 0017](adr/0017-accessibility.md))

## Results

- **Scope:** 14 milestones; 109 API operations across 11 business modules; 13 Flyway migrations; 19
  architecture decision records.
- **Verification:** API unit and integration tests against real PostgreSQL and Redis (every response checked against
  the contract), web unit tests, 13 browser specs covering both parties' journeys, the demo, the PWA and
  accessibility, and a staged load test, all in CI.
- **Security:** every endpoint is enumerated and tested for anonymous, outsider and tampered-token access; CSP and
  HSTS on both apps; dependency audits and Dependabot.
- **Operations:** Prometheus metrics with suggested alerts, JSON logs with request IDs, an admin panel that can
  suspend accounts but can't read anyone's tenancy, a runbook, and a free-tier deployment that takes about an hour.

## What I'd do next

- **A pilot with real tenancies**, to learn whether landlords will review an inspection item by item, or need a
  faster "accept all except" flow.
- **Hindi and Kannada.** The record matters most to people least comfortable with English legalese.
- **Signed timestamps from a third party** (RFC 3161) on locked records, so the evidence doesn't rest on trusting
  Rentora's clock.
- **Scanned agreements:** OCR before the explainer, since many agreements are printed, signed and photographed.
- **A native camera flow** that captures several photos per item faster than the browser's file picker.
