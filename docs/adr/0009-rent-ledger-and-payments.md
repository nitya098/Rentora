# 9. Rent: a double-entry ledger, gateway payments and receipts

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

Rent and the deposit are where landlord–tenant disputes start ("I paid that in cash", "that payment was for last month"). Both sides need one statement they both trust, payments made online must never be lost or counted twice, and everything has to stay correct when a webhook is retried, a browser closes mid-payment or two people act at once.

## Decision

**Charges from the terms.** The agreed terms (rent, deposit, due day, start and end date) are turned into charges by a pure function: the deposit is due on the start date, rent per calendar month on the due day. A part month at the start or end is charged by the day (rent × days ÷ days in the month, half-up to the paisa; the end date is inclusive). Charges appear 31 days before they're due, so the next one is always visible. Generation runs on every rent page load and in the daily job; `INSERT … ON CONFLICT DO NOTHING` on a unique (tenancy, kind, month) key makes it idempotent under concurrency.

**Double-entry ledger.** Each tenancy has its own books with five accounts: owed by tenants (receivable), rent income, deposit liability, money with the gateway, money paid to the landlord directly. Every event is one journal entry whose lines balance:

| Event | Debit | Credit |
|---|---|---|
| Rent charged | Owed by tenants | Rent income |
| Deposit charged | Owed by tenants | Deposit liability |
| Paid online | Gateway | Owed by tenants |
| Paid directly (confirmed) | Paid to landlord | Owed by tenants |
| Offline payment voided | the reverse of the original entry | |

Correctness is enforced three times: the service refuses unbalanced entries; a deferred constraint trigger re-adds every entry at commit (so even hand-written SQL can't commit an unbalanced entry); and entries, lines and charges are append-only (triggers reject `UPDATE`/`DELETE`). A unique (kind, reference) key means each charge or payment is posted at most once. Mistakes are corrected with reversing entries, never edits. The rent page shows a live trial balance.

**Allocation.** Payments are pooled and applied oldest charge first (FIFO), the usual convention and what tenants expect. Per-charge "paid/overdue" is derived from the ledger, not stored, so it can't drift. Overpayment becomes an advance that covers the next charges.

**Online payments (Razorpay, test mode).** The server creates an order for the exact amount, which can't exceed what's payable. The browser opens Razorpay Checkout and sends back the payment ID and signature. The server verifies the signature (HMAC-SHA256 of `order_id|payment_id` with the key secret) before crediting. Razorpay's webhook is verified against the raw body (HMAC-SHA256 with the webhook secret). Its event ID is recorded so redeliveries are acknowledged without effect, and its amount and currency must match the order exactly or nothing is credited. The browser callback and the webhook usually race; a row lock on the payment and an idempotent capture make whichever arrives second a no-op. A reconciler checks orders still open after 10 minutes with the gateway (catching missed webhooks) and marks orders unpaid after 24 hours as failed. Razorpay live keys are refused unless explicitly allowed.

**Simulated gateway.** For local development, CI and demos, a simulated gateway signs checkout results and webhooks exactly like Razorpay, so the real verification code runs without an account. The app refuses to start with it outside `local`, `test` and `docker`; production defaults to online payments disabled until Razorpay keys are set.

**Offline payments.** A landlord recording money they received counts at once (it's an admission against their own interest). A tenant's report waits for the landlord to confirm or reject it with a reason. A landlord can void a confirmed offline payment with a reason; this posts a reversal, and the receipt is stamped VOID.

**Receipts.** Every settled payment gets a receipt with a sequential number, issued in the same transaction as the ledger entry. What it was applied to is frozen in the receipt (append-only), so it reads the same later. The PDF shows the amount in Indian words ("Rupees One Lakh … Only").

**Serialisation.** Charge creation and settlement take a per-tenancy transaction-scoped advisory lock, so a receipt's allocation is computed against a stable view; different tenancies never wait for each other.

**Reminders.** A daily job (9:00 India time) creates due charges and emails reminders 3 days before, on the day, and 3 and 10 days late. Only the latest stage that applies is sent, and only within a week of it starting, so a backlog never becomes a burst of emails. A (charge, stage) row is inserted before sending; if two servers run the job, only the one whose insert succeeds sends.

## Consequences

- Both sides see the same statement, derived from books that provably balance and can't be edited.
- Online payments are verified twice (browser signature and webhook), and missed webhooks are recovered automatically.
- Gateway fees, refunds through the gateway and settlement to the landlord's bank (Razorpay Route) are out of scope for test mode. Deposit refunds come with move-out (M7).
- On a host that sleeps when idle (Render free), the daily job only runs if the instance is awake at 9:00; charges are still created whenever someone opens the rent page.
