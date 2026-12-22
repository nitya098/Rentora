# 14. Transactional email outbox, in-app notifications, verifiable documents

Date: 2026-12-22

## Status

Accepted

## Context

Until M9, Rentora sent each email inside the request that caused it, synchronously, on a best-effort basis.
That meant three problems:

- An SMTP outage silently lost the message.
- A transaction that rolled back after the send had already emailed people about something that didn't happen.
- Every request that notified someone waited on the mail server.

People also had no record inside the app of what had happened, and no way to turn emails down.

Separately, Rentora's PDFs (inspection reports, receipts, settlement statements) are meant to be shown to people
outside the app: a new landlord, a mediator, a consumer forum. Those people had no way to tell a genuine PDF from
an edited one.

## Decision

**Transactional outbox for every email.** Mailers keep their interfaces but write a row to `outbox_emails` in the
caller's transaction. A rolled-back change therefore sends nothing, and a committed one is never lost.

After commit, a hook wakes `OutboxDispatcher` on a virtual thread, so emails still go out within a second. A
15-second poll is the safety net for wake-ups lost to a restart, and also drives retries.

How the dispatcher works:
- It claims a batch with `FOR UPDATE SKIP LOCKED` and a two-minute lease (`claimed_until`).
- It sends with no transaction or connection held.
- It records the result: success, or a retry with exponential backoff from 30 seconds up to 6 hours. After 8
  attempts the email is marked DEAD.
- Several API instances can run it together. A crash mid-send only delays a message until its lease ends.
- Delivery is at least once: a crash between sending and recording can repeat an email.

**Secrets don't linger.** Login codes and invite links are marked sensitive. Their body is replaced once sent (or
given up on), they never appear in logs, and they never become in-app notifications. Sent rows are deleted after
30 days.

**In-app notifications come from the same notices.** `Notifier` turns each notice into an outbox email and, for
people who have an account, a notification row:
- the title is the subject;
- the body is the first paragraph;
- the link is the in-app path.

Per-category email preferences decide whether the email is written. The notification is always created, and
account emails can't be turned off. The web app polls the unread count (every minute and on focus) rather than
holding a socket open, which suits free hosting and many short-lived instances.

**Verifiable documents.** Each PDF download is a separately issued document:
- **Code:** a random 12-character Crockford base32 code (60 bits: not guessable, not enumerable, easy to retype).
- **Printed on the PDF:** a "check this copy" block with a vector QR code at the end, and the code in every page
  footer.
- **Registered:** the SHA-256 of the finished file goes into an append-only `issued_documents` table (enforced by
  a trigger), in its own transaction.

The public `/verify/{code}` page shows only the document type, title, issue time, city, size and fingerprint:
no names, address or amounts. It's rate limited per IP. The visitor checks their copy by choosing the file: the
browser computes SHA-256 locally and the file is never uploaded.

We chose a hash register over digital signatures (PAdES). Signatures need a certificate chain and a validating
reader to mean anything. A hash register is simple, private and enough to answer "is this exactly what Rentora
issued?"

## Consequences

- Email is eventually consistent, normally within a second.
- Email failures are visible: metrics (`rentora_emails_total`, `rentora_outbox_pending`, `rentora_outbox_dead`)
  and the admin panel.
- Each download is a new document with its own code. A verification therefore proves a copy is unchanged, not that
  it's the latest version.
- Notification links are paths derived from the email's last link. Mailers that point at a tenancy also attach
  the tenancy; others notify without one.
- Background polling needs the API awake (as with other jobs on the free plan). The after-commit wake-up covers
  normal traffic.
