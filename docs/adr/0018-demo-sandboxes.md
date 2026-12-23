# 18. One-click demo in isolated, self-deleting sandboxes

Date: 2026-12-23

## Status

Accepted

## Context

Rentora is a two-party product. To see what it does, someone needs a landlord and a tenant, a confirmed tenancy, a
signed move-in record with photos, months of rent and a few repairs. Signing up with two email addresses and
working through all of that takes most of an hour, which is more than a visitor (or a recruiter reading a portfolio)
will give it.

A shared, pre-filled "demo account" is the usual shortcut, and it is the wrong one here:
- every visitor sees what the previous one typed;
- one visitor can invite a real email address, or deface the data for the next;
- it is a real account inside the production database, next to real users' evidence.

The demo had to be one click, show a lived-in tenancy, and be unable to send anything anywhere or touch real data,
even through a bug in the application.

## Decision

**A sandbox per visitor.** `POST /api/v1/demo {role}` creates a `demo_sandboxes` row, two fictional accounts (Asha
Rao, tenant; Ravi Kumar, landlord) and seeds one tenancy through the normal services, so the data is exactly what
the app would make: the tenancy confirmed by both, a move-in inspection with six drawn photos, reviewed, signed and
locked; four months of rent with receipts and one payment waiting for the landlord; a repair closed with its cost
and one acknowledged; an agreement explained by the built-in reader with a question asked. The visitor is signed in
on the side they chose and can switch sides with one click. Seeding takes about a second, in one transaction.

**Isolation, in two layers.**

The application refuses everything that could reach outside the sandbox:

| Path out | Guard |
|---|---|
| Email | Sandbox accounts use `@demo.rentora.invalid` (RFC 2606, undeliverable by definition); the OTP service and notifier skip `.invalid` addresses |
| Invites | Refused in a sandbox tenancy; accepting needs both sides in the same world (`Sandboxes.sameWorld`) |
| Payment gateway | Rent mode is `DISABLED` for a sandbox, and creating an order returns 409 |
| AI provider | The explainer runs with `allowAi = false`: the built-in reader only |
| Account deletion, administration | Deletion returns 409; sandbox accounts are left out of admin counts and search and can't be suspended |

The database enforces the boundary itself (migration V13), so a future code path can't forget a guard:
- `users_sandbox_email`: an account is a sandbox account **if and only if** its email is in the demo domain;
- a trigger sets every tenancy's `sandbox_id` from its creator, so a sandbox account can only create sandbox
  tenancies;
- a trigger refuses any membership that crosses the boundary, in either direction. Everything a user can see in
  Rentora hangs off tenancy membership, so this one rule is the isolation.

**Deletion that can't hit real evidence.** Inspections, ledger entries, audit events and issued documents are
append-only or locked, enforced by triggers. The guard functions now allow a `DELETE` only when the transaction has
set `rentora.sandbox_purge = on` **and** the row belongs to a sandbox tenancy. `SandboxPurge` sets the flag, deletes
in dependency order with every statement scoped to the sandbox, and removes stored files after commit. A wrong
statement fails instead of deleting real rows; `DemoFlowIT` checks that even the purge can't delete real evidence.

**Expiry.** A sandbox lives `RENTORA_DEMO_LIFETIME` (2 hours) or until **End demo**. Once expired, its accounts are
treated as suspended at once (sessions and tokens refused), and `DemoJobs` deletes it within 5 minutes. The purge
test snapshots the row count of every table before a sandbox is created and requires each to be back to exactly
that count after it is deleted.

**Abuse limits.** Starting requires the `X-Rentora-Client: web` header (like refresh and logout, so another site
can't start sessions in the background), 5 starts per address per hour, and at most 200 live sandboxes
(503 "try again in a few minutes" beyond that). The demo is off unless `RENTORA_DEMO_ENABLED=true`.

**In the web app**, `/demo` starts it (a real account is signed out first), and a demo bar on every app page says
whose view this is, how long is left, and offers **Switch** and **End demo**. Ending uses a full page load, so no
part of the demo session survives in memory.

## Consequences

- A visitor sees the whole product, from both sides, in one click, and nothing they do is visible to anyone else.
- Demo data lives in the production database, but the database itself keeps it apart, and it deletes itself.
- Sandbox timestamps are real: Rentora stamps records with the server time, and the seeder doesn't fake it. Rent
  history is dated four months back (charges come from the agreed terms), but inspections and repairs show today.
  The demo page says so.
- Each new table that hangs off a tenancy must be added to `SandboxPurge`. The purge test fails if a sandbox leaves a
  row behind anywhere, so a forgotten table is caught in CI.
- The per-address limit uses the client address the platform reports, like the login rate limits. Behind a proxy
  that address can be spoofed; the global cap of live sandboxes bounds the damage.
