# 15. Privacy, data rights and account lifecycle

Date: 2026-12-23

## Status

Accepted

## Context

Rentora holds personal data about real people and their homes: names, emails, addresses, IP addresses, payments
and photos taken inside the flat. India's Digital Personal Data Protection Act, 2023 (DPDP) expects a service like
this to:

- tell people what it collects and why, and record their consent;
- let them get a summary of their data, correct it and have it erased;
- keep data only as long as its purpose needs.

Until M10, Rentora had none of this. Photos could also carry EXIF metadata (the GPS position of the home, the phone
model, the time taken) that was then shown to the other party and embedded in reports.

Erasure collides with Rentora's core promise. A locked inspection, a receipt or a settlement is shared evidence:
the other party relies on it, and its record hash and document fingerprints must stay verifiable. Deleting those
rows when one party leaves would destroy the other party's evidence.

## Decision

**Delete by anonymising.** Deleting an account keeps the `users` row (shared records point at it) but replaces the
email with `deleted-<id>@deleted.rentora.invalid` and the name with "Deleted user", and sets `deleted_at`. In the
same transaction it:

- erases everything that is only the user's own: notifications, email preferences, agreement questions, sessions,
  login code requests, and email still waiting to be sent to them;
- revokes invites they sent that are still open;
- cancels their draft tenancies;
- adds a line to the activity log of each tenancy they were in.

Records they made in a tenancy (inspection items, photos, payments, repairs, claims) stay, attributed to "Deleted
user". Record hashes and fingerprints don't include names or emails, so they remain valid.

**Refused while a tenancy is in progress.** An account can't be deleted while a tenancy is being confirmed or is
active, because the other party would lose the person they are dealing with mid-tenancy. The API says which
tenancy blocks it.

**Two steps, confirmed by email.** The user asks for a 6-digit code, which is emailed (sensitive outbox row, wiped
once sent) and then entered. The code is an HMAC in Redis, valid for 10 minutes with 5 guesses; at most 3 codes an
hour. A stolen access token alone can't delete an account.

Deleted accounts are refused like suspended ones by the per-request token check (`SuspendedUsers`), and their
refresh tokens are deleted, so every session ends at once. Signing in with the same email later creates a new,
unrelated account.

**Export is the user's own data only.** `GET /me/export` streams a ZIP containing:
- `data.json`: their account, consent, tenancies, payments they made or recorded, repairs, notices, agreement
  questions, issued documents, activity, notifications, preferences, sessions and login code requests;
- the photos they uploaded, exactly as stored, so their SHA-256 matches the reports.

Other members' records are theirs and are left out; members can see them in the app. Secrets (code and token
hashes) are never exported. The data is collected before the response starts, so an error is a normal error
rather than a truncated ZIP. Exports are limited to 3 an hour.

**Consent is a recorded version.** `users.terms_version` and `terms_accepted_at` record which notice was accepted
and when. The version lives in `Terms.CURRENT_VERSION` and in the web app's `lib/legal.ts`; the API refuses any
other version. New users agree on the welcome step. Anyone who hasn't accepted the current version sees a gate
before the app, so changing the version asks everyone again.

**Metadata is stripped on upload.** `ImageMetadata` removes metadata segments without re-encoding:
- JPEG: APP1 (EXIF, XMP), APP3 to APP13, APP15 and comments; ICC colour profiles, JFIF and Adobe segments are kept;
- PNG: `eXIf`, `tEXt`, `iTXt`, `zTXt` and `tIME`;
- WebP: `EXIF` and `XMP`, with the VP8X flags and RIFF size fixed up.

The pixels are kept bit for bit, and the fingerprint is computed on what is stored. The one exception is a JPEG
whose EXIF says to rotate it: it is turned upright and re-encoded at quality 0.92, because dropping the tag would
show it sideways. A file whose structure can't be walked is stored as uploaded rather than lost. Already stored
photos are not rewritten: their fingerprints are part of locked records.

**Retention is a daily job.** It deletes:
- login code requests after 1 day;
- sessions 30 days after they expire;
- notifications after 1 year.

Outbox purging (30 days) was already in place. Tenancy records are never purged automatically.

## Consequences

- Rentora can answer access and erasure requests from the app, without an operator touching the database.
- "Deleted user" appears in shared histories. That is intended: the evidence stays, the identity goes.
- An admin can't restore a deleted account: the email is gone. Anyone wanting back in signs up again.
- Photos uploaded before M11 may still carry metadata. They can't be rewritten without breaking locked record
  hashes; a future re-sign scheme would be needed to clean them.
- The terms and privacy pages are template wording for a portfolio project and need legal review before a real
  launch.
