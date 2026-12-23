# Operations runbook

What to watch, where to look, and what to do when something goes wrong. Deployment itself is in
[deploy.md](deploy.md).

## Health and status

| Where | What it tells you |
|---|---|
| `GET /actuator/health/readiness` | `UP` when the API is ready to serve requests. Use it for uptime checks (the admin panel shows database and Redis separately) |
| `GET /actuator/health/liveness` | The process is alive (restart it if not) |
| `/app/admin` (administrators) | Database and Redis latency, schema version, payment/AI/storage modes, jobs, usage counts, stuck payments |
| `GET /actuator/prometheus` | All metrics, with `Authorization: Bearer $RENTORA_METRICS_TOKEN` |
| Logs (JSON in `prod`) | Every line has the request ID that the client received in `X-Request-Id` |

## Metrics

Scrape `/actuator/prometheus` every 60 s. Grafana Cloud's free tier can do this with a "Metrics endpoint"
integration: bearer-token auth, using the token above. The built-in metrics cover HTTP (`http_server_requests_seconds`,
by URI template and status), the JVM, the Hikari pool (`hikaricp_connections_*`) and the system.

Rentora's own:

| Metric | Labels | Meaning |
|---|---|---|
| `rentora_logins_total` | `result` = success, wrong_code, suspended | Login code checks |
| `rentora_payment_webhooks_total` | `outcome` = applied, ignored, duplicate, invalid_signature | Razorpay webhooks |
| `rentora_payments_settled_total`, `…_rupees_total` | `method` | Rent payments settled |
| `rentora_agreement_requests_seconds` | `kind`, `engine`, `outcome` = ok, fallback | Explanations and questions |
| `rentora_ai_tokens_total` | `type` = prompt, completion | AI usage, for cost |
| `rentora_jobs_seconds` | `job`, `outcome` | Background jobs |
| `rentora_emails_total` | `outcome` = sent, failed, dead | Outbox deliveries (failed = will retry) |
| `rentora_outbox_pending`, `rentora_outbox_dead` | | Emails waiting, and given up on |
| `rentora_jobs_last_success_seconds` | `job` | When each job last succeeded (Unix time) |
| `rentora_demo_started_total` | `role` = tenant, landlord | Demo sandboxes started |
| `rentora_demo_sandboxes` | | Demo sandboxes not yet expired |

### Suggested alerts

| Alert | Condition (PromQL sketch) | First steps |
|---|---|---|
| API errors | `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m])) > 0.02` | Search the logs for `ERROR`; take the request ID from a failing response |
| Slow API | p95 of `http_server_requests_seconds` > 1 s for 10 min | Check `hikaricp_connections_pending`, database CPU, recent deploys |
| Connection pool starved | `hikaricp_connections_pending > 0` for 5 min | Raise `DATABASE_POOL_SIZE` within the plan's limit; look for long transactions |
| Webhook signatures failing | `increase(rentora_payment_webhooks_total{outcome="invalid_signature"}[1h]) > 3` | Webhook secret mismatch, or someone probing; compare `RAZORPAY_WEBHOOK_SECRET` with the dashboard |
| AI falling back | `rate(rentora_agreement_requests_seconds_count{outcome="fallback"}[30m]) > 0` | Provider down, quota exhausted or key revoked; users still get the built-in reading |
| Rent job missed | `time() - rentora_jobs_last_success_seconds{job="rent-daily"} > 26*3600` | The API was asleep at 9:00 IST (free plan) or the job failed; see logs. It catches up on the next run |
| Email backlog | `rentora_outbox_pending > 50` for 15 min, or `increase(rentora_outbox_dead[1h]) > 0` | Check SMTP credentials and the provider's status; the admin panel shows the oldest waiting email. Pending ones send on their own once the server answers |
| Demo busy or abused | `rentora_demo_sandboxes` near `RENTORA_DEMO_MAX_ACTIVE`, or `time() - rentora_jobs_last_success_seconds{job="demo-purge"} > 1800` | Starts are already limited per address; check the logs for one address starting many. Raise the cap, or turn the demo off with `RENTORA_DEMO_ENABLED=false` |
| Login abuse | `increase(rentora_logins_total{result="wrong_code"}[15m]) > 50` | Rate limits already apply; check IPs in logs |

## Common incidents

**Payments stuck "open".** The admin panel shows open online orders older than the reconciliation window. The
reconciler checks them with Razorpay every 5 minutes while the API is awake. If they stay, check the Razorpay
dashboard for the order, and that `RAZORPAY_KEY_*` are the test keys of the same account.

**Emails aren't arriving.** The admin panel's system status shows the outbox: pending, given up (DEAD) and sent in
the last day. Pending emails retry by themselves (30 s, 1 min, 2 min… up to 6 h). DEAD ones failed 8 times: fix
the cause (often SMTP credentials or a rejected sender address), then requeue them:
`UPDATE outbox_emails SET status = 'PENDING', attempts = 0, next_attempt_at = now() WHERE status = 'DEAD';`
Login codes and invite links can't be requeued because their content is wiped; those people simply request a
new one.

**Someone asks whether a PDF is genuine.** Send them to `/verify` with the code printed at the bottom of every page
(or let them scan the QR code). The page compares their file in their own browser. A mismatch means the file was
changed, or it's a different download (each download has its own code).

**A user reports a stolen or abused account.** In the admin panel, search the email and **Suspend** with a reason.
That ends all their sessions at once, refuses new logins, and rejects their access tokens within 30 seconds on
every instance. **Restore** undoes it. Both are written to the administrator log, which can't be edited.

**Someone asks for their data, or to be deleted.** Both are self-service on the profile (**Your data**). If they
can't sign in any more (lost access to the email), don't act on an email from another address: you can't confirm
it's them. If deletion is refused, it's because a tenancy is being confirmed or active; they need to cancel or end
it first. Answer within 30 days, as the privacy notice promises. Details: [privacy.md](privacy.md).

**A personal data breach.** Contain it first (rotate secrets, suspend accounts). Then record what happened, which
data and how many people were affected, and notify the people affected and the Data Protection Board of India as
the DPDP rules require. `users`, `refresh_tokens` and `login_challenges` show who signed in from where;
`audit_events` and `admin_actions` show what changed.

**The AI explainer is down or too expensive.** Set `RENTORA_AI_PROVIDER=NONE` and redeploy: explanations continue
with the built-in reader. Past explanations stay as they were.

**The demo.** Sandboxes delete themselves; nothing needs doing day to day. To turn it off, set
`RENTORA_DEMO_ENABLED=false` and redeploy: existing sandboxes still expire and are deleted on schedule. To end every
sandbox now (for example before a database export), expire them:
`UPDATE demo_sandboxes SET expires_at = now();`. Their accounts stop working at once, and within 5 minutes the
clean-up job deletes everything they contain, in the right order and files included. Don't delete sandbox rows by
hand: they span many tables, and the database refuses to delete inspection, ledger and audit records outside that
job. Sandbox accounts never appear in the admin panel and can't be suspended; they don't need to be.

**Rotating a secret.**

| Secret | What rotating it does |
|---|---|
| `RENTORA_JWT_SECRET` | Everyone's access token stops working; they get a new one through refresh, and stay signed in |
| `RENTORA_OTP_PEPPER` | Login codes already sent stop working |
| `RENTORA_STORAGE_SIGNING_KEY` | Photo links already on screen expire; pages fetch new ones |
| `RENTORA_METRICS_TOKEN` | Update the scraper too |
| Razorpay keys or webhook secret | Change them in Razorpay and Render together |

**Restore from backup.** Neon keeps point-in-time history: create a branch at a time before the incident, check it,
then point `DATABASE_URL` at it. Photo keys are never reused, so an older database can't point at the wrong photo.
Photos uploaded after the restore point remain in R2 unreferenced. Photos and agreements deleted after it will be
missing, unless R2 object versioning is turned on. Migrations (Flyway) run forward automatically on start.

## Administrators

Set `RENTORA_ADMIN_EMAILS` (comma-separated) and redeploy. Administrators see `Admin` in their account menu. They
see counts and system state, can search accounts and suspend or restore them, and can't open anyone's tenancy,
photos, agreement or payments. Administrators can't be suspended from the panel; remove them from the variable
instead.
