# 13. Production hardening: tested access control, metrics, administration, offline photos

Date: 2026-12-22

## Status

Accepted

## Context

Rentora holds evidence people may rely on in a dispute and records money. Before real users, it needed proof that
access control holds everywhere (not only where someone remembered to test), a way to see that it's healthy, a
way to act on abuse, and inspections that work in empty flats with poor signal. It runs on free tiers with one
small API instance.

## Decision

**Access control is tested by inventory.** `EndpointSecurityIT` reads every route from Spring's handler mapping.
Anonymous calls must get 401 except on a short, explicit public list. A signed-in outsider must get nothing (404,
or 400/405/415 before any data is read) from every tenancy and admin route. A new endpoint is covered
automatically, so forgetting a membership check fails the build. Token tampering (altered, unsigned, foreign key,
expired, wrong issuer) has its own test.

**Defensive headers on both apps.** The API returns only JSON, PDFs and images, so it sends
`Content-Security-Policy: default-src 'none'; frame-ancestors 'none'; sandbox`, `no-referrer` and HSTS. The web app
sends a CSP allowing only itself, the API and Razorpay Checkout. Inline scripts and styles are allowed because
Next.js injects its bootstrap inline. Nonces would need every page rendered dynamically, which conflicts with
static prerendering. Frames, plugins, form targets and base URLs are locked down.

**Metrics: Micrometer with a Prometheus endpoint behind its own token.** Pull-based scraping works with any
Prometheus-compatible service (Grafana Cloud's free tier included), and adds no outbound agent or SDK. The
endpoint is closed unless `RENTORA_METRICS_TOKEN` is set, and the token is compared in constant time. Business
metrics use low-cardinality labels only (no user, tenancy or payment IDs).

**Administrators by configuration.** `RENTORA_ADMIN_EMAILS` decides who is an administrator, not a database flag,
so no bug or SQL access can create one. Administrators see counts and system state and can suspend or restore
accounts, but can't open tenancy content. Non-administrators get the same 404 for every admin URL, checked
before the request body is read. Admin actions go to an append-only table (trigger-enforced).

**Suspension that takes effect.** Suspending revokes all refresh tokens, refuses new login codes (with the same
response as for anyone else) and rejects access tokens. Rejecting tokens is a JWT validator reading a set of
suspended IDs cached for at most 30 seconds, so there's no database query per request and multiple instances
agree within 30 seconds. Refreshing the set is non-blocking. The load test showed why: a `synchronized` refresh
deadlocked the connection pool on virtual threads (docs/performance.md).

**Offline photo queue in the browser.** Inspection photos are compressed, saved in IndexedDB and uploaded in
order when possible. They survive reloads, retry on reconnect and every 15 seconds, and are owned per account.
Temporary failures (network, 401, 408, 429, 5xx) wait for the next retry. Refusals stop the photo and offer
Retry or Discard. A service worker would also allow uploading with the tab closed, but it adds caching and
update complexity, so it was left out. Conditions and notes still need a connection.

**End-to-end and load tests live in the repository and run in CI**, against the real jar and production web build
with Postgres and Redis services, an email catcher and a stand-in AI provider.

## Consequences

- Access-control regressions fail CI even for endpoints nobody wrote a test for.
- Operators need a scraper and a token to see metrics. Without them, the admin panel and logs still work.
- A suspended user's existing access token can work for up to 30 seconds on another instance.
- `'unsafe-inline'` remains in the web CSP for scripts. XSS protection rests on React's escaping and on the API
  never serving HTML.
- The photo queue lives in one browser. Clearing site data before upload loses queued photos, and the banner says
  to keep the page open.
