# 6. Inspection evidence: checklist snapshots, server-side fingerprints and signed photo links

- **Status:** Accepted
- **Date:** 2026-12-21

## Context

The move-in inspection is the evidence used months later to decide who pays for what. It has to show what each item looked like on day one, and it must be hard for either side to change that afterwards. People record it on phones, often on poor mobile data.

## Decision

**Checklist snapshot.** Starting an inspection copies the property's rooms and items into `inspection_items`. Later edits to the room list don't change what was recorded. Items can still be added during the walkthrough.

**Conditions and completion.** Each item is `GOOD`, `WORN`, `DAMAGED`, `NOT_WORKING`, `MISSING` or `NOT_APPLICABLE`, with an optional note, plus who recorded it and when. Completing requires every item to have a condition and a note on every damaged, broken or missing item, so the record is specific enough to settle a dispute. A completed inspection is read-only; reopening it is audited. (M4 adds per-item review and a final lock.)

**Photos as evidence.**
- Uploads go through the API, not straight to storage, so the **server** computes the SHA-256 of the exact stored bytes and records its **own** receive time. Neither value comes from the client.
- The file type is decided by its magic bytes (JPEG, PNG, WebP), not the file name or `Content-Type`; JPEG and PNG are fully decoded so truncated or disguised files are rejected.
- Storage writes never overwrite an existing object (`CREATE_NEW` on disk, `If-None-Match: *` on S3).
- If the database transaction fails after a file is stored, the file is deleted; deletes of photos happen only after the transaction commits.
- Only the uploader can remove a photo, only while the inspection is in progress, and the removal is audited with the photo's fingerprint.
- The browser resizes photos to 2048 px JPEG before upload (a 4 MB phone photo becomes ~400 KB). The fingerprint covers the uploaded file, which is what Rentora vouches for.

**Storage.** A `PhotoStorage` interface with a local-disk implementation (default, zero setup) and an S3-compatible one for Cloudflare R2, MinIO or AWS. The S3 adapter is tested in CI against an S3 emulator.

**Photo links.** `<img>` tags can't send a Bearer token, so the API returns links signed with HMAC-SHA256 over `photoId:expiry`, valid for 15 minutes. A leaked link expires, and its signature can't be moved to another photo or extended.

## Consequences

- A fingerprint shows a file hasn't changed since Rentora received it; it does not prove the photo was honest. Both sides reviewing the same photos (M4) covers that gap.
- Uploads use API bandwidth. Direct-to-storage uploads with presigned URLs would scale further but would move fingerprinting off the server; not worth it at this scale.
- Upload retries are in memory: a photo that failed to upload is lost if the page is closed. A persistent offline queue is a later improvement.
