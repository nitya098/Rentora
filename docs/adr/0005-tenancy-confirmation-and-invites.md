# 5. Versioned two-party confirmation, invite links and an append-only audit log

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

Rentora is only useful if both sides trust that they agreed to the same thing. A record either side can quietly edit later is worthless as evidence. Tenants also often start alone and bring the landlord in later, usually over WhatsApp.

## Decision

**Versioned confirmation.** A tenancy's property details and terms (rent, deposit, dates, due day, notice) share one `terms_version`.
- Any change bumps the version, clears every other member's confirmation and auto-confirms the person who made the change.
- Confirming sends the version the member was looking at. If it no longer matches, the API answers `409`, so nobody can confirm something they haven't seen.
- When at least one landlord and one tenant have joined and every member has confirmed the current version, the tenancy becomes `ACTIVE` and its details are locked.
- `@Version` optimistic locking on the tenancy row stops two simultaneous edits from silently overwriting each other.

**Membership and access.** One landlord per tenancy (enforced by a partial unique index), any number of tenants (flatmates). Every tenancy endpoint loads the tenancy through one access check; non-members get `404`, not `403`, so IDs can't be probed.

**Invites.** 256-bit random tokens, stored only as SHA-256, single-use, valid for 7 days, revocable. An optional email restricts acceptance to that account; without one, the link works for whoever holds it (useful for sharing on WhatsApp). Previewing an invite needs no login; accepting does.

**Audit log.** Every change writes an `audit_events` row in the same transaction, with a human-readable summary such as "Ravi Kumar changed the terms (rent ₹25,000 → ₹27,000)". A database trigger rejects `UPDATE` and `DELETE` on the table, so even a bug or a compromised app account can't rewrite history through normal SQL.

**Money** is stored as `BIGINT` paise and sent as integers; only the UI converts to rupees.

## Consequences

- Both sides can always see who changed what and that the other side confirmed it.
- Adding a member to an already active tenancy is refused for now; a flatmate joining later would need everyone to re-confirm, which is a later feature.
- Rooms and items are not part of the confirmed terms. They are the inspection checklist, which gets its own per-item sign-off in M3/M4.
