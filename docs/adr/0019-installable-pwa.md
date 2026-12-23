# 19. Installable PWA that never caches personal data

Date: 2026-12-23

## Status

Accepted

## Context

Inspections are done on a phone, walking through an empty flat, often with poor signal. Since M9, photos taken
offline are queued on the device (IndexedDB) and uploaded in order when the connection returns. What was missing:
Rentora couldn't be installed to the home screen, and opening it without a connection showed the browser's error
page.

A service worker could cache much more (pages, tenancy data, photos) to make the app browsable offline. But every
API response in Rentora is personal and shared between two people: a cached page is someone's rent history or
their flat's photos, left on a device after they sign out, possibly a shared or borrowed one. And a stale cached
record contradicts the core promise that both sides see the same, current record.

## Decision

**Installable:** a web app manifest (`app/manifest.ts`: standalone, starts at `/app`, the theme's ivory) with
192 and 512 px icons, maskable versions with the mark inside the safe zone, and an Apple touch icon. The icons are
drawn from the logo's geometry by `web/scripts/make-icons.py`, so they stay consistent with the brand.

**A deliberately small service worker** (`public/sw.js`), registered only in production builds:

| Request | Handling |
|---|---|
| `/_next/static/*` (content-hashed build files), `/icons/*` | Cache first. Safe: a file's name changes when its content does. At most 300 entries |
| Page navigations | Network only. If the network fails: the cached `/offline` page |
| `/api/*`, page data (`?_rsc=`), other methods, other origins | Not intercepted at all |

On install it caches `/offline` and the scripts, styles and fonts that page references, read from its HTML, so it
renders properly offline. The offline page explains that records live on the server, that an inspection already
open keeps saving photos on the device, and reloads itself shortly after the connection returns (the `online`
event can fire a moment before requests get through). Old caches are deleted
when a new worker activates. `sw.js` is served `no-store`, so a new version is picked up on the next visit, and the
CSP allows workers and the manifest only from the same origin.

**A network failure is not a sign-out.** Opening the app restores the session from the refresh cookie. Before,
any failure of that call counted as "signed out" and sent the user to the login page, whose own navigation then
failed offline and left a spinner. Now only a refused cookie (401/403) means signed out; if the API doesn't answer,
signed-in pages say **Can't reach Rentora**, with **Try again**, and retry by themselves when the browser reports
the connection is back. Found by e2e spec 13, which flips the network off and on.

## Consequences

- Rentora installs on Android, iOS and desktop, starts quickly, and fails gracefully offline.
- No page or API response is ever written to the cache. Signing out, or ending a demo, leaves nothing personal in
  the browser beyond the photo upload queue, which already existed and empties itself as photos upload.
- Tenancies can't be browsed offline. That is the intended trade-off; the offline inspection workflow is still
  covered by the upload queue.
- Tests: unit tests run `sw.js` against fake worker globals (what is cached and what isn't); e2e spec 13 checks the
  manifest and icons, registration, the cache contents after using a real (demo) tenancy, and the offline page
  with both the page and the worker offline.
