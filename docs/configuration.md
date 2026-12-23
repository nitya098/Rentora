# Configuration reference

Every setting is an environment variable. Local development needs none of them: the defaults match
`docker-compose.yml`. A deployment sets the ones marked **required**; [deploy.md](deploy.md) walks through where each
value comes from, and [`render.yaml`](../render.yaml) lists them for Render.

The API **refuses to start** outside the `local`, `test` and `docker` environments while any secret still has its
`dev-only` default, so a forgotten secret fails loudly instead of running insecurely. Never commit real values: keep
them in your host's secret settings. `DeploymentConfigTest` fails the build if `render.yaml` or `docker-compose.yml`
sets a variable the API doesn't read, or if this page leaves one out.

## API

### Runtime

| Variable | Default | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | none | **Required:** `prod` when deployed (JSON logs, trusts the host's `X-Forwarded-*` headers, online payments off by default) |
| `RENTORA_ENV` | `local` | **Required:** the environment name, e.g. `staging` or `prod`; shown in the admin panel and `/api/v1/meta` |
| `PORT` | `8081` | HTTP port (Render sets it) |
| `JAVA_TOOL_OPTIONS` | none | JVM flags; `render.yaml` sizes the heap for a 512 MB instance |
| `RENTORA_JOBS_ENABLED` | `true` | Background jobs: rent charges and reminders, repair reminders, payment reconciliation, retention, demo clean-up |
| `RENTORA_API_DOCS_ENABLED` | `true` | Serve the API reference (`/api/docs`) and description (`/api/openapi.json`) |

### Secrets

Generate each with `openssl rand -base64 48` (Render generates them for you).

| Variable | Purpose |
|---|---|
| `RENTORA_JWT_SECRET` | **Required.** Signs access tokens (32+ characters) |
| `RENTORA_OTP_PEPPER` | **Required.** Hashes login codes (32+ characters) |
| `RENTORA_STORAGE_SIGNING_KEY` | **Required.** Signs expiring photo links (32+ characters) |
| `RENTORA_METRICS_TOKEN` | Enables `/actuator/prometheus` for a scraper presenting it as a bearer token (32+ characters) |

### Database and Redis

| Variable | Default | Purpose |
|---|---|---|
| `DATABASE_URL` | `jdbc:postgresql://localhost:5433/rentora` | **Required.** JDBC URL; add `?sslmode=require` for a hosted database |
| `DATABASE_USERNAME`, `DATABASE_PASSWORD` | `rentora` | **Required.** Database credentials |
| `DATABASE_POOL_SIZE` | `10` | Connections per API instance; stay within your plan's limit |
| `REDIS_URL` | `redis://localhost:6379` | **Required.** Rate limits and suspension checks; `rediss://` for TLS |

### Web addresses and cookies

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_WEB_URL` | `http://localhost:3000` | **Required.** The public web address, used in email links and the QR codes on PDFs |
| `RENTORA_CORS_ORIGINS` | `http://localhost:3000` | **Required.** Web origin(s) allowed to call the API directly, comma-separated |
| `RENTORA_COOKIE_SECURE` | `true` | Send the refresh-token cookie over HTTPS only. Set `false` only for plain-HTTP test setups |

### Email

| Variable | Default | Purpose |
|---|---|---|
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` | **Required.** SMTP server (locally, Mailpit) |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | none | **Required** for real providers: SMTP login |
| `MAIL_SMTP_AUTH`, `MAIL_STARTTLS` | `false` | **Required:** `true` for real providers |
| `RENTORA_MAIL_FROM` | `Rentora <no-reply@rentora.local>` | **Required.** Sender, using an address your provider has verified |

### Photo and document storage

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_STORAGE_TYPE` | `filesystem` | `filesystem` or `s3` (deployments: `s3`, since free hosts have no lasting disk) |
| `RENTORA_STORAGE_ROOT` | `./data/photos` | Folder for `filesystem` storage |
| `RENTORA_S3_ENDPOINT`, `RENTORA_S3_BUCKET` | none | S3-compatible storage such as Cloudflare R2. Keep the bucket private |
| `RENTORA_S3_ACCESS_KEY`, `RENTORA_S3_SECRET_KEY` | none | A key limited to that bucket |
| `RENTORA_S3_REGION` | `auto` | `auto` for R2 |

### Inspections

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_REVIEW_PERIOD` | `7d` | Time the other side has to review an inspection before it can be finalised |

### Online payments

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_PAYMENTS_GATEWAY` | `SIMULATED` locally, `DISABLED` in `prod` | `RAZORPAY`, `DISABLED`, or `SIMULATED` (refused in production) |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | none | Razorpay **test-mode** keys; live keys are refused |
| `RAZORPAY_WEBHOOK_SECRET` | none | The webhook secret set in the Razorpay dashboard |

### Agreement explainer

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_AI_PROVIDER` | `NONE` | `NONE` (built-in reader only, nothing leaves Rentora) or `OPENAI_COMPATIBLE` |
| `RENTORA_AI_API_KEY`, `RENTORA_AI_MODEL` | none | Required with a provider, e.g. a Google AI Studio key and a Gemini Flash model |
| `RENTORA_AI_BASE_URL` | Gemini's OpenAI-compatible endpoint | Any `https` OpenAI-style API |
| `RENTORA_AI_PROVIDER_NAME` | `Google Gemini` | Shown to users before anything is sent |
| `RENTORA_AI_TIMEOUT` | `90s` | Longest wait before falling back to the built-in reading |
| `RENTORA_AI_REASONING_EFFORT` | none | Passed through for models that take it (`low`, `medium`, `high`) |
| `RENTORA_AI_JSON_MODE` | `true` | Set `false` for providers that reject `response_format` |

### Administration

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_ADMIN_EMAILS` | none | Comma-separated emails that can open the admin panel |

### Public demo

| Variable | Default | Purpose |
|---|---|---|
| `RENTORA_DEMO_ENABLED` | `false` | Offer the one-click demo at `/demo` (`render.yaml` turns it on) |
| `RENTORA_DEMO_LIFETIME` | `2h` | How long a sandbox lasts before it's deleted (5 minutes to 1 day) |
| `RENTORA_DEMO_MAX_ACTIVE` | `200` | Sandboxes alive at once; further starts get "try again in a few minutes" |
| `RENTORA_DEMO_PER_IP_PER_HOUR` | `5` | Sandboxes one address can start per hour |

What the demo can and can't do: [ADR 0018](adr/0018-demo-sandboxes.md).

## Web app

| Variable | When | Purpose |
|---|---|---|
| `API_PROXY_TARGET` | Runtime and build, deployments | The API's URL, e.g. `https://rentora-api.onrender.com`. The web app proxies `/api/*` there, so the browser talks to one origin |
| `NEXT_PUBLIC_API_URL` | Build, local only | Where the browser calls the API when there is no proxy (default `http://localhost:8081`). Leave unset with `API_PROXY_TARGET` |
| `NEXT_PUBLIC_PRIVACY_CONTACT` | Build | Email shown on `/privacy` and `/terms` for data requests and grievances |
