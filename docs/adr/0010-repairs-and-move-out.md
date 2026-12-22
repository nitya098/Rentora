# 10. Repairs, notice and a move-out inspection compared with move-in

- **Status:** Accepted
- **Date:** 2026-12-22

## Context

Deposit disputes come down to two questions: was the damage there before, and was it reported and handled during the stay? The move-in record (ADR 0007) answers the first only if the move-out record can be compared with it item by item. Repairs need a shared, timestamped history so neither side can later claim something was never reported or never fixed. And the tenancy needs a clear end date, which drives the last month's rent and when move-out happens.

## Decision

**Notice to vacate.** Either side can give notice. The date must respect the agreed notice period and can't be after the agreed end date. Only the giver can withdraw it, before the date and before the move-out inspection starts. At most one notice is in force (a partial unique index). The tenancy's effective last day is the earlier of the agreed end date and the notice date.

**Rent follows the end date.** The rent schedule (ADR 0009) uses the effective last day, so the final month is charged by the day. A month already charged in full when notice arrives is never edited. Instead a signed **rent adjustment** row and a matching ledger entry (rent income against what the tenants owe) correct it. Withdrawing the notice posts the opposite adjustment. Adjustments are folded into their month for display and allocation, so the statement shows every step while the charges list stays simple.

**Move-out inspection.** It can start once the move-in record is locked (it's the baseline) and the last day is at most 14 days away. It copies exactly the move-in record's items, including any added during that walkthrough, and each links to its move-in counterpart (`baseline_item_id`). Everything else (walkthrough, photos, review, signatures, lock, fingerprint, amendments) is the same machinery as move-in. The fingerprint includes the baseline link, added only for move-out so existing move-in fingerprints don't change.

**Comparison.** Conditions are ranked Good < Worn < Damaged = Not working < Missing, and a higher rank at move-out is *worse*. N/A has no rank, so a switch to or from it is *changed*: people look at it, but it isn't counted as damage. Items added at move-out are *new*. Each item shows its move-in condition, note and photos. The move-out report lists every worse item first ("Good → Damaged"), then prints each worse item's move-in photos beside its move-out photos.

**Repairs.** Tickets are numbered per tenancy and go OPEN → ACKNOWLEDGED → IN_PROGRESS → RESOLVED → CLOSED.
- The landlord acknowledges, starts and resolves, optionally recording the cost and who paid. A tenant confirms the fix or reopens it with a reason. The reporter can cancel before work starts.
- Urgency sets the response time (24 hours, 3 days, 7 days). Past it, the landlord is emailed once. A resolved ticket closes itself after 7 days without a reply.
- Every comment, photo and status change is an append-only event. Photos are fingerprinted like inspection photos and never deleted, because they are evidence.

**Shared photo plumbing.** Uploads (size limit, magic-byte check, SHA-256, rollback-safe storage) and signed-link lookup were extracted so inspections and repairs share one implementation and one photo endpoint.

## Consequences

- At settlement (M7), damage claims can point at items that are worse than at move-in, with both sets of photos. Tenant-paid repair costs are recorded for the same purpose.
- Rent, notice and the ledger stay consistent without ever editing a posted charge.
- Ending a tenancy early by mutual agreement (a date inside the notice period) isn't supported yet; notice must respect the agreed period.
