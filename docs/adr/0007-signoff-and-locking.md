# 7. Review, sign-off and a database-enforced lock

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

A move-in record only settles a deposit dispute if both sides agreed to it, or had a fair chance to object and didn't. It must then stay exactly as agreed. Landlords often don't respond, so the process can't depend on everyone acting.

## Decision

**Who signs what.** Completing the walkthrough counts as the completer's signature. Every other member reviews each item (accept, or dispute with a required reason and optional photos marked as dispute evidence), then signs. Disputes don't block signing; they stay on the record next to the original entry.

**Deadline and silence.** Completing sets a review deadline (7 days by default, `RENTORA_REVIEW_PERIOD`). The record locks automatically once a landlord and a tenant have joined and everyone has signed. After the deadline any member can lock it; anyone who never signed is recorded as **NO_RESPONSE**, which the app and the report never present as agreement. Reopening during review clears all reviews and signatures, and is audited.

**Lock.** Locking stores a SHA-256 *record fingerprint* over a canonical, ordered serialisation of every item, condition, note, photo fingerprint, review and signature. Database triggers then reject any `UPDATE` or `DELETE` on the inspection and everything in it, so not even a bug or a compromised app account can change signed evidence through SQL. Timestamps are kept at microsecond precision by the app's clock, so a record hashes the same before saving and after reloading.

**Integrity check.** Any member can re-verify: the API recomputes the record fingerprint and re-hashes every stored photo, reporting mismatches. Swapping a photo in the storage bucket is detected.

**Corrections.** After locking, members add dated **amendments**, optionally tied to an item. They are append-only (trigger-enforced) and printed in a separate section of the report.

**Report.** A PDF is generated server-side with PDFBox and the brand fonts (Inter and Fraunces, embedded as subsets, which also cover ₹). Before locking every page is marked DRAFT; after locking it carries the record fingerprint, signatures with times, disputes, photo thumbnails with their own fingerprints and receive times, and amendments.

## Consequences

- Both sides can show a third party exactly what was agreed, what was disputed and when, and prove it hasn't changed.
- A completed record can't be corrected after locking, only amended; reopening is only possible during review.
- Report text uses Latin-script fonts: names in other scripts render as "?". Adding script-specific fonts (Noto) is a later improvement.
