# Privacy and data protection

How Rentora handles personal data, mapped to India's Digital Personal Data Protection Act, 2023 (DPDP). The design
is in [ADR 0015](adr/0015-privacy-and-account-lifecycle.md); the user-facing text is at `/privacy` and `/terms`.

> This is an engineering record for a portfolio project, not legal advice. Have the notice and terms reviewed
> before a real launch.

## What is collected, and where

| Data | Where | Why |
|---|---|---|
| Email, name | `users` | Sign-in; shown to the other party on records |
| Consent (version, time) | `users.terms_version`, `terms_accepted_at` | Proof of consent (DPDP s.6) |
| Property address, rent, deposit, dates | `properties`, `tenancies` | The shared record |
| Inspections, photos, repairs, notices, claims | inspection, repair, move-out and settlement tables; photo storage | The shared record |
| Payments, receipts | `payments`, `receipts`, ledger | The shared record |
| Agreement text, questions | `agreement_*` | The explainer |
| IP address, browser | `login_challenges.requested_ip`, `refresh_tokens.ip`, `user_agent` | Security, abuse prevention |
| Emails | `outbox_emails` | Reliable delivery |
| Notifications, preferences | `notifications`, `notification_preferences` | In-app updates |
| Demo: fictional accounts and records, session IP and browser | sandbox rows in the tables above (`sandbox_id`), `refresh_tokens` | The one-click demo (ADR 0018) |
| Demo: starts per IP address | Redis key `demo:ip:<address>` | Abuse prevention |

Not collected: passwords, card or bank details (handled by the payment provider), photo location or device
metadata (stripped on upload since M11).

## DPDP mapping

| DPDP | Rentora |
|---|---|
| s.5 Notice | `/privacy`: what, why, who sees it, retention, rights, complaints |
| s.6 Consent, recorded and withdrawable | Welcome-step checkbox and the in-app gate record the version; deleting the account withdraws consent |
| s.8(3) Accuracy | Profile edits the name; tenancy records are corrected with the other party, as they were made |
| s.8(5) Security safeguards | OTP sign-in, short-lived tokens, rotating refresh tokens, membership checks on every route (tested by `EndpointSecurityIT`), signed photo links, rate limits, CSP and HSTS |
| s.8(6) Breach notification | Operational duty; see the operations runbook |
| s.8(7) Erase when the purpose is served | `RetentionJob`, table below |
| s.11 Right to access | `GET /api/v1/me/export`: ZIP of the user's data and photos |
| s.12 Correction and erasure | Profile edits; `POST /api/v1/me/delete` (anonymisation, below) |
| s.13 Grievance redressal | Contact address on `/privacy` (`NEXT_PUBLIC_PRIVACY_CONTACT`), 30-day reply |

## Retention

| Data | Kept for | Enforced by |
|---|---|---|
| Login code requests (email, IP) | 1 day | `RetentionJob` |
| Sessions (device, IP) | 30 days after expiry | `RetentionJob` |
| In-app notifications | 1 year | `RetentionJob` |
| Outbox emails | 30 days; secrets wiped on send | `OutboxDispatcher` |
| Account | Until deleted | user |
| Demo sandboxes, including their sessions' IP and browser | 2 hours (`RENTORA_DEMO_LIFETIME`), or until ended | `SandboxPurge` |
| Demo starts per IP address | 1 hour | Redis key expiry |
| Tenancy records | Indefinitely, as shared evidence; anonymised when a party deletes their account | design |

The job runs daily at 03:17 IST (`rentora.privacy.retention-cron`), is idempotent and safe on several instances.

## Account deletion

1. `GET /api/v1/me/delete` shows what blocks deletion (tenancies being confirmed or active) and which drafts would
   be cancelled.
2. `POST /api/v1/me/delete/request` emails a 6-digit code (10 minutes, 5 guesses, 3 codes an hour).
3. `POST /api/v1/me/delete {code}` anonymises the account in one transaction and ends every session. A final email
   confirms it.

| Erased | Kept, attributed to "Deleted user" |
|---|---|
| Email, name, last login | Inspections, photos, payments, receipts, repairs, notices, claims, activity log |
| Notifications, preferences, agreement questions | Issued-document register (codes, fingerprints) |
| Sessions, login code requests, pending email | |
| Open invites they sent (revoked) | |

## Photo metadata

Uploads are stripped of EXIF (GPS, device, time), XMP, IPTC and comments before storage. The pixels are not
re-encoded except to turn a sideways JPEG upright. The browser also re-encodes most photos before upload; the
server step covers the cases where it doesn't. Photos stored before M11 are unchanged, because locked records
include their fingerprints.
