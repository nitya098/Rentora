# 11. Deposit settlement: negotiated deductions, posted to the ledger

- **Status:** Accepted
- **Date:** 2026-12-22

## Context

The security deposit (often two to six months' rent in India) is where tenancies end badly. A landlord deducts an amount; the tenant has no say and no record. Everything Rentora records earlier (the signed move-in baseline, the move-out comparison, repairs, the ledger) exists to make this moment fair and checkable. The settlement must let both sides negotiate each deduction, give a clear answer when one side goes quiet, and leave the books balanced with nothing left owing.

## Decision

**Who and when.** The landlord starts the settlement once the move-out inspection is locked, or after the tenancy's last day. Tenants don't see the draft.

**Deductions with evidence.** Each deduction has a kind (damage, missing item, cleaning, repair, utilities, other), a description and an amount. It can link to a move-out inspection item and/or a repair ticket. Linked items show their move-in and move-out condition, notes and photos side by side. Items worse than at move-in are suggested.

**Negotiation, per deduction.**
- Once proposed, the tenants have 7 days. For each deduction they accept, or dispute it with a reason and optionally the amount they would accept.
- The landlord can only lower an amount or withdraw it, never raise one or add a new one. Lowering to (or below) the tenants' offer settles that deduction; otherwise it goes back to them.
- When nothing is left undecided, the settlement is agreed (basis ALL_ACCEPTED).
- After the deadline, the landlord can treat deductions the tenants never answered as accepted (basis DEADLINE_PASSED). Disputed ones can't be: they must be lowered to an accepted amount or withdrawn. The statement PDF, with both positions and the evidence, is the hand-off for mediation if neither side moves.

**Posting the result.** At agreement, under the tenancy's books lock:
1. Each agreed deduction becomes a charge to the tenants (Dr owed by tenants, Cr deductions). It then appears on the rent statement and in allocation like any other charge.
2. The whole deposit liability is set against what the tenants owe (Dr deposit liability, Cr owed by tenants).

What the tenants owe afterwards is −(deposit − unpaid − deductions). Negative means a refund is due; positive means a balance they pay through the existing rent payments (online or offline). The totals and a SHA-256 fingerprint of the agreed record are frozen. A database trigger then forbids any change to the claims.

**Refund.** The landlord records the refund (method, date, reference), posted as Dr owed by tenants, Cr paid by landlord. It only completes the settlement when a tenant confirms it arrived. If they report it didn't, a reversing entry is posted and the settlement returns to agreed, with the history kept. Where the tenants owe a balance instead, the settlement completes when a payment brings what they owe to zero (a payment-settled event).

**End of tenancy.** Settled ⇒ the tenancy becomes ENDED. Rent stops, actions are disabled, and every record stays readable for both sides.

## Consequences

- No settlement figure is typed in by hand: deposit, unpaid rent and deductions all come from the books, so the refund amount can't be wrong.
- Silence has a defined outcome (accepted after 7 days), but disagreement never resolves silently.
- Escalation (mediation, consumer forum) happens outside the app, using the statement; Rentora doesn't decide disputes.
- Refunds are recorded, not paid through the gateway (payouts need Razorpay Route or a bank integration).
