# Deploying Rentora on free tiers

This puts Rentora on the internet for a demo or pilot at no cost. Total setup time is about an hour.

```
Browser ──► Vercel (Next.js web app)
              │  /api/* is proxied server-side, so the browser only ever talks to one origin
              ▼
            Render (Spring Boot API, Docker) ──► Neon (PostgreSQL)
                                             ──► Upstash (Redis, rate limits)
                                             ──► Cloudflare R2 (photos, private bucket)
                                             ──► Brevo or any SMTP provider (login codes, invites)
```

| Piece | Service | Free tier notes |
|---|---|---|
| Web | Vercel Hobby | Non-commercial use |
| API | Render free web service | Sleeps after 15 minutes idle; the first request then takes about a minute |
| Database | Neon free | Plenty for a pilot |
| Redis | Upstash free | Use the `rediss://` URL (TLS) |
| Photos | Cloudflare R2 | 10 GB free, no egress fees |
| Email | Brevo free SMTP (or Resend, Mailgun, SES) | Verify the sender address or domain |

Every variable is described in [configuration.md](configuration.md). Generate secrets yourself where needed with `openssl rand -base64 48`. Never commit them; enter them only in each provider's dashboard.

## 1. Database: Neon

1. Create a project in a region near your users (Singapore for India).
2. From **Connection details**, choose the JDBC format. You need three values:
   - `DATABASE_URL`: `jdbc:postgresql://<host>/<db>?sslmode=require`
   - `DATABASE_USERNAME`, `DATABASE_PASSWORD`
3. Nothing else: Flyway creates the schema on the API's first start.

## 2. Redis: Upstash

Create a Redis database (Mumbai or Singapore) and copy the **TLS** URL as `REDIS_URL` (`rediss://default:<password>@<host>:6379`).

## 3. Photos: Cloudflare R2

1. Create a bucket, e.g. `rentora-photos`. Leave public access **off**: Rentora serves photos through signed, expiring links.
2. Create an **R2 API token** with *Object Read & Write* on that bucket only.
3. Note `RENTORA_S3_ENDPOINT` (`https://<account-id>.r2.cloudflarestorage.com`), `RENTORA_S3_BUCKET`, `RENTORA_S3_ACCESS_KEY`, `RENTORA_S3_SECRET_KEY`. The region is `auto`.

## 4. Email: SMTP

Emails go through a database outbox and are retried if the provider is down, so a short outage only delays them.
`RENTORA_WEB_URL` must be the public web address: it goes into email links and the QR codes on PDFs.

With Brevo: verify your sender, then use host `smtp-relay.brevo.com`, port `587` and the SMTP login and key from *SMTP & API*. Set `RENTORA_MAIL_FROM` to e.g. `Rentora <no-reply@yourdomain.com>` using the verified sender.

## 5. API: Render

1. **New → Blueprint**, pick this repository. Render reads `render.yaml` and creates `rentora-api`. It generates `RENTORA_JWT_SECRET`, `RENTORA_OTP_PEPPER` and `RENTORA_STORAGE_SIGNING_KEY` for you.
2. Fill in the remaining variables from steps 1–4, plus:
   - `RENTORA_WEB_URL`: your Vercel URL, e.g. `https://rentora.vercel.app` (used in emails)
   - `RENTORA_CORS_ORIGINS`: the same URL
3. Deploy. When `/actuator/health` returns `{"status":"UP"}` at `https://rentora-api.onrender.com/actuator/health`, the API is ready.

The API refuses to start if any of the three secrets still has its `dev-only` default, so a misconfigured deploy fails loudly instead of running insecurely.

### Online rent payments (optional): Razorpay test mode

The API starts with online payments **disabled**; rent tracking, offline payments, receipts and reminders work without them.

1. Sign up at Razorpay and switch the dashboard to **Test Mode**. Under *Account & Settings → API Keys*, generate a key pair (`rzp_test_…`).
2. Under *Webhooks*, add `https://rentora-api.onrender.com/api/v1/webhooks/razorpay` with a secret you generate, and tick `payment.captured`, `payment.failed` and `order.paid`.
3. On Render set `RENTORA_PAYMENTS_GATEWAY=RAZORPAY`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET`, and redeploy. The log line `Online payments: Razorpay (test mode)` confirms it.
4. Pay with Razorpay's test cards or test UPI ID (`success@razorpay`). No real money moves. Live keys (`rzp_live_…`) are refused by design.

### Agreement explainer with AI (optional): Google Gemini

Without this, agreements are explained by Rentora's built-in reader, which never sends text anywhere.

1. Create an API key in Google AI Studio. Check its current free-tier limits and data-use terms, and tell your users which provider reads their agreement (the app shows the provider name before anything is sent).
2. On Render set `RENTORA_AI_PROVIDER=OPENAI_COMPATIBLE`, `RENTORA_AI_API_KEY` and `RENTORA_AI_MODEL` (a current Gemini Flash model name from the Gemini docs), and redeploy. The log line `Agreement explainer: Google Gemini model …` confirms it.
3. Another provider: also set `RENTORA_AI_BASE_URL` (any `https` OpenAI-style API) and `RENTORA_AI_PROVIDER_NAME`. If it rejects `response_format`, set `RENTORA_AI_JSON_MODE=false`.
4. Before relying on a model, score it on the evaluation set: `RENTORA_EVAL_AI_API_KEY=… RENTORA_EVAL_AI_MODEL=… mvn test -Dtest=LiveAiEvalTest` (see docs/agreement-explainer.md).

Explanations are limited to 10 per tenancy per day and questions to 30 per user per day (`rentora.ai.analyses-per-day`, `questions-per-day`). If the provider fails or times out, users get the built-in reading with a note.

### Public demo

The blueprint turns on the one-click demo (`RENTORA_DEMO_ENABLED=true`), so visitors can try Rentora at `/demo`
without signing up. Each visitor gets a sandbox: two fictional accounts (Asha, the tenant, and Ravi, the landlord) and
a tenancy with a locked move-in record, photos, rent history, repairs and an explained agreement. It is safe to leave
on next to real users:

- Sandbox accounts use the reserved `demo.rentora.invalid` domain, so no email can be sent for them. They can't
  invite anyone, join or be joined by a real account, pay online, use the AI provider, or delete themselves.
- The database enforces the boundary too: a sandbox user can't become a member of a real tenancy (or the other way
  round), and evidence in real tenancies stays undeletable.
- Sandboxes are deleted, files included, after `RENTORA_DEMO_LIFETIME` (2 hours), or when the visitor presses **End
  demo**. An expired sandbox stops working at once, even before the clean-up job (every 5 minutes while the API is
  awake) deletes it.
- Admin counts and search leave sandboxes out.
- Starts are limited to 5 per address per hour and 200 sandboxes at a time (`RENTORA_DEMO_PER_IP_PER_HOUR`,
  `RENTORA_DEMO_MAX_ACTIVE`). Each one is a few hundred database rows and six small photos.

To run a deployment for real users only, set `RENTORA_DEMO_ENABLED=false`: `/demo` then says the demo isn't
available, and the landing page still links to it. Reasoning: [ADR 0018](adr/0018-demo-sandboxes.md).

### Administrators and monitoring

1. Set `RENTORA_ADMIN_EMAILS` to your own email (comma-separate several) and redeploy. After logging in, **Admin**
   appears in the account menu.
2. The blueprint generates `RENTORA_METRICS_TOKEN`. To collect metrics, add `https://rentora-api.onrender.com/actuator/prometheus`
   as a bearer-token scrape target in Grafana Cloud (free tier) or any Prometheus, using that token. Suggested
   alerts: [operations.md](operations.md).
3. Add an uptime check on `/actuator/health/readiness`. A free scheduler pinging it also keeps the free Render
   instance awake for the daily jobs.

## 6. Web: Vercel

1. **Add New → Project**, import the repository, and set **Root Directory** to `web`.
2. Add the environment variable `API_PROXY_TARGET` = `https://rentora-api.onrender.com` (your Render URL, no trailing slash).
   Leave `NEXT_PUBLIC_API_URL` unset: with the proxy on, the app uses same-origin `/api/...` calls automatically.
   Set `NEXT_PUBLIC_PRIVACY_CONTACT` to the address that answers data requests; it appears on `/privacy` and `/terms`.
   It is built into the pages, so redeploy after changing it.
3. Deploy, then open the site, log in with your email and check the code arrives.

The web app is an installable PWA: on Vercel's HTTPS address, Chrome and Edge offer **Install** in the address bar
and Android offers **Add to Home screen**; on an iPhone, use **Share → Add to Home Screen**. The service worker keeps
only the app's build files and an offline page, never pages or API responses
([ADR 0019](adr/0019-installable-pwa.md)). Nothing needs configuring.

## Smoke test

- [ ] Landing page loads. **Try the demo → Start as Asha** opens a tenancy within a few seconds (on the free plan,
      allow a minute if the API was asleep). The yellow demo bar shows the time left. **Switch to Ravi Kumar**, then
      **End demo**: you are back on `/demo`. No email arrives anywhere, and the admin panel's counts haven't changed.
- [ ] Log in with an email code.
- [ ] Create a tenancy, invite a second email, accept it in a private window, confirm.
- [ ] Start the inspection, upload a photo from a phone, complete it.
- [ ] As the second user, dispute one item and sign; the record locks and both receive an email.
- [ ] Download the PDF; run **Verify integrity**.
- [ ] Rent tab: as the landlord, record a cash payment and download its receipt; the books show **Balanced**.
- [ ] Repairs tab: as the tenant, report a repair with a photo; as the landlord, acknowledge it and mark it fixed; confirm as the tenant.
- [ ] Move-out tab: give notice; the Rent tab shows the last day and a part-month charge. Withdraw it again.
- [ ] Deposit tab (after a locked move-out): as the landlord, add a deduction linked to a worse item and send it; dispute it as the tenant with a counter-offer; meet it; record and confirm the refund. The tenancy shows **Ended**.
- [ ] Agreement tab: upload a text PDF of an agreement and press **Explain it**; points cite clauses (C1, C2…) and a term you recorded differently in Rentora shows **Differs**. Ask a question.
- [ ] Notifications: record a payment as the landlord; the tenant's bell shows it and the email arrives. Turn off "Rent and payments" emails on the profile and check the next one only appears in the app.
- [ ] Verify: download a receipt, open the link printed at its end (or scan the QR code), choose the same PDF: **Genuine and unchanged**.
- [ ] Admin: with your email in `RENTORA_ADMIN_EMAILS`, open **Admin**: database and Redis show **Up**. Suspend a test account and check its open session is signed out; restore it.
- [ ] Offline: on a phone, start an inspection, turn on airplane mode, add a photo (it says **Saved on this device**), turn it off; the photo uploads.
- [ ] `curl -i https://rentora-api.onrender.com/actuator/prometheus` answers 401; with `-H "Authorization: Bearer $RENTORA_METRICS_TOKEN"` it returns metrics.
- [ ] Privacy: a new account must tick the terms box on the welcome step. On the profile, **Download my data** gives a
      ZIP; upload a phone photo and check the stored copy has no location (e.g. `exiftool` shows no GPS). Delete a
      test account that has no active tenancy: the code arrives by email, the app signs out, and the other party sees
      "Deleted user".
- [ ] API reference: `https://<web>/api/docs` shows the Rentora API through the proxy, with no console errors.
      To keep it private, set `RENTORA_API_DOCS_ENABLED=false` on the API.
- [ ] Accessibility, beyond the automated audit: tab through login, a tenancy and the inspection with the keyboard
      only; zoom to 200%; try one flow with a screen reader (NVDA on Windows, VoiceOver on a phone).
- [ ] Install: on a phone, add the site to the home screen; it opens without the browser bar. Turn on airplane mode
      and open a page: **You're offline** appears, and the page comes back by itself when you reconnect.
- [ ] With Razorpay test keys: as the tenant, pay online with a test card; the payment shows **Paid** with a receipt.

## Operating notes

- **Logs:** the `prod` profile writes JSON logs. Every response carries `X-Request-Id`; search the Render logs for it.
- **Cold starts:** the free Render instance sleeps. Upgrade the plan or ping `/actuator/health` on a schedule if that matters for a pilot.
- **Retention** (old login code requests, expired sessions, year-old notifications) runs daily at 03:17 IST while the
  API is awake; missed days catch up on the next run.
- **Repair reminders** (overdue responses, auto-close after a week) run hourly while the API is awake.
- **Demo clean-up** runs every 5 minutes while the API is awake. Expired sandboxes can't be used even while it
  sleeps; they are deleted when it wakes.
- **Rent reminders** go out from a daily job at 9:00 India time, which only runs while the API is awake. On the free plan, have a free scheduler (e.g. cron-job.org) call `/actuator/health` at about 8:55 IST.
- **Backups:** Neon keeps point-in-time history on its free tier; R2 objects are never overwritten by the app.
- **Uploads through the proxy:** photos are resized in the browser to about 0.3–1 MB, well within proxy request limits.
