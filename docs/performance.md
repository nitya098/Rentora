# Performance

How the API behaves under load, how it was measured, and what the measurement found.

## How it's measured

`load/run.mjs` (Node 22, no dependencies) sets up active tenancies, each with a confirmed tenant and landlord,
then runs virtual users in stages. Each user acts for one tenancy, in a loop with no pause between requests:

- the screens people open most: `/me`, the tenancy list, the tenancy, Rent, Repairs, Agreement;
- every 10th loop, a repair report (writes a ticket, an event and two emails);
- every 10th loop, an offline rent payment recorded by the landlord (ledger entry, receipt, emails, under the
  tenancy's advisory lock).

```bash
node e2e/support/stack.mjs start                   # API jar + web + email catcher (needs Postgres and Redis)
STAGES="10:30,25:30,50:30,100:30" PAIRS=10 node load/run.mjs
node e2e/support/stack.mjs stop
```

In PowerShell, set the stages first: `$env:STAGES = "10:30,25:30,50:30,100:30"; $env:PAIRS = "10"; node load/run.mjs`.

CI runs a short version (10 and 25 users, 15 s each) after the browser tests.

## Results (22 December 2026)

Everything on one 2-core cloud VM: API (Java 21, virtual threads, default 10-connection pool), PostgreSQL 16,
Redis, the Next.js server and the load generator. So these are lower bounds: the generator itself takes CPU
from the API.

| Concurrent users | Requests/s | Errors | p50 | p95 | p99 |
|---|---|---|---|---|---|
| 10 | 180 | 0 | 36 ms | 170 ms | 306 ms |
| 25 | 353 | 0 | 61 ms | 146 ms | 220 ms |
| 50 | 459 | 0 | 99 ms | 208 ms | 292 ms |
| 100 | 543 | 0 | 170 ms | 370 ms | 504 ms |

The 10-user stage includes JIT warm-up. Throughput levels off at about 550 requests a second, where both CPU
cores are saturated. Latency then grows with the queue, but nothing fails. Recording a payment is the slowest
request (p95 under 500 ms at 100 users): it writes the ledger, renders a receipt and sends email inside one
transaction.

At the free-tier scale Rentora targets, this is a large margin. 100 users with no think time is roughly the
load of several thousand real people, who pause between clicks.

## What it found

The first run failed requests at 50 users, one exactly every 30 seconds. The suspended-account check (M9) used a
`synchronized` refresh. On Java 21 virtual threads, requests waiting for that monitor pin their carrier thread.
With two cores, the waiting requests pinned every carrier, while the refreshing request waited for a database
connection held by requests that now couldn't run. Each stall lasted until the pool's 30-second timeout.

The fix: one request refreshes the cached set with `ReentrantLock.tryLock()`, and the rest use the current set
without waiting. The pool timeout is also lowered to 10 s, so a starved request fails fast. After the fix: no
errors up to 100 users, and no pool timeouts in the API log.

The lesson for this codebase: there is no `synchronized` code on request paths; use `java.util.concurrent` locks.

## After M10 (email outbox)

Sending email moved out of the request: writes now only insert an outbox row, and the dispatcher sends after
commit. A short run on the same machine (22 December 2026) shows the effect at 10 users:

| Request (10 users) | p50 before | p50 after | p95 before | p95 after |
|---|---|---|---|---|
| POST …/repairs | 108 ms | 55 ms | 240 ms | 110 ms |
| POST …/rent/payments | 200 ms | 127 ms | 430 ms | 272 ms |

At 50 users throughput was about 350 requests a second with 0 errors. That is lower than the 459 measured in M9,
because about 200 emails were also being sent in the background to the local mail catcher on the same two cores.
On a real deployment the mail provider does that work elsewhere.

## Tuning

| Setting | Default | Notes |
|---|---|---|
| `DATABASE_POOL_SIZE` | 10 | Keep it within your Postgres plan's connection limit; requests hold a connection only briefly |
| Agreement AI timeout | 90 s | Runs outside any transaction, so slow AI replies don't hold connections |
| Rate limits | see `application.yml` | Per IP, email, tenancy and user; stored in Redis, so they hold across instances |
