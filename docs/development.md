# Development guide

How to run, test and change Rentora on your own machine. Deployment is in [deploy.md](deploy.md), every setting in
[configuration.md](configuration.md), and the API, area by area, in [api-guide.md](api-guide.md).

## Running locally (Windows, macOS or Linux)

**Prerequisites:** Java 21, Maven 3.9+, Node.js 20.9+ and Docker Desktop.

```bash
# 1. Start Postgres, Redis and Mailpit
docker compose up -d

# 2. Start the API on http://localhost:8081
cd api
mvn spring-boot:run

# 3. In a second terminal, start the web app on http://localhost:3000
cd web
cp .env.example .env.local      # Windows (cmd): copy .env.example .env.local
npm install
npm run dev
```

Open http://localhost:3000 and log in with any email address: the code arrives in Mailpit at http://localhost:8025.

To try the one-click demo locally, start the API with the demo on (`RENTORA_DEMO_ENABLED=true`; in PowerShell
`$env:RENTORA_DEMO_ENABLED="true"` before `mvn spring-boot:run`) and open http://localhost:3000/demo.

Or run everything in containers, demo included: `docker compose --profile app up --build`.

### Using Java 21 without changing your global setup

The build refuses to run on anything older than Java 21 and says so clearly. If another JDK is your default, select Java 21 for the current terminal only:

```powershell
# PowerShell (adjust the path to where your JDK 21 is installed)
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version   # should print 21
```

```bash
# macOS / Linux
export JAVA_HOME=/path/to/jdk-21 && export PATH="$JAVA_HOME/bin:$PATH"
```

In IntelliJ IDEA, set **Project Structure → Project → SDK** to 21; that also only affects this project.

### Useful URLs

| URL | What |
|---|---|
| http://localhost:3000 | Web app |
| http://localhost:8081/api/v1/meta | API name, version and environment |
| http://localhost:8081/api/docs | API reference (Swagger UI); the OpenAPI description is at `/api/openapi.json` |
| http://localhost:8081/actuator/health | API and database health |
| http://localhost:8025 | Mailpit inbox (emails sent by the app) |
| `localhost:5433` | Docker PostgreSQL (user, password and database: `rentora`) |

**Ports:** the API defaults to **8081** and Docker PostgreSQL is published on host port **5433**, so neither clashes with a natively installed PostgreSQL (5432) or another app on 8080. The defaults already match `docker-compose.yml`, so no environment variables are needed locally. To use different ports, set `PORT` and `DATABASE_URL` for the API and `NEXT_PUBLIC_API_URL` in `web/.env.local`.


## Changing the API

The OpenAPI description is generated from the code and committed, and the web app's types are generated from it.
Change the code, then regenerate and commit both; CI fails if either is stale.

```powershell
cd api; mvn verify "-Dit.test=OpenApiContractIT" "-Drentora.openapi.update=true"   # contract/openapi.json
cd web; npm run api:types                                                          # src/lib/api/schema.ts
```

Quote the `-D…` options in PowerShell: unquoted, it splits `-Dit.test=…` at the dot. The quotes are harmless in bash.

## Adding a table

Tables that hang off a tenancy must also be cleared by `SandboxPurge` (the demo clean-up). `DemoFlowIT` fails if a
demo sandbox leaves a row behind in any table, so CI catches a forgotten one.

## Tests

### API and web

Works the same in PowerShell, bash and zsh:

```powershell
cd api; mvn test        # unit and web-layer tests, no Docker needed
cd api; mvn verify      # also integration tests against real PostgreSQL and Redis (Testcontainers: needs Docker)
cd web; npm run api:check; npm run lint; npm run typecheck; npm test; npm run build
```

`mvn verify` also tests the S3 storage adapter when `RENTORA_TEST_S3_ENDPOINT` points at an S3 emulator (CI uses
`moto_server -p 5555`).

No Docker? Point the integration tests at the PostgreSQL and Redis you already run, with a throwaway database:

```powershell
# PowerShell
$env:RENTORA_TEST_EXTERNAL = "true"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5433/rentora_test"
$env:REDIS_URL = "redis://localhost:6379"
cd api; mvn verify
```

```bash
# bash / zsh
RENTORA_TEST_EXTERNAL=true DATABASE_URL=jdbc:postgresql://localhost:5433/rentora_test \
  REDIS_URL=redis://localhost:6379 mvn -f api/pom.xml verify
```

Web unit tests run every file in parallel. On a slow or busy machine they still have room (15 s per test, 3 s for
`findBy…`); a test that needs more than a couple of seconds is a bug in the test.

### Browser tests

The 13 browser specs drive headless Chrome against the real API and the production web build, with an email
catcher and a stand-in AI provider. Everything is Node and Java, so the same steps work on Windows, macOS and Linux.

**You need:** Java 21, Node.js 22+, PostgreSQL and Redis running (`docker compose up -d`), and Chrome or Edge.
Chrome and Edge are found in their usual install folders; otherwise set `CHROME_PATH` to the executable. Ports 8081,
3000, 1025 and 5600 must be free: stop `mvn spring-boot:run`, `npm run dev` and Mailpit (the compose file's Mailpit
uses 1025) first, or run `docker compose up -d postgres redis` instead.

**Windows (PowerShell):**

```powershell
docker compose up -d postgres redis
cd api;  mvn -q package -DskipTests;  cd ..
cd web;  npm ci;  npm run build;  cd ..
cd e2e;  npm ci
npm run stack:start       # email catcher, stand-in AI, API on :8081, web on :3000; waits until they answer
npm test                  # all 13 specs, about 6 minutes; or e.g. `node run.mjs 04 12` for some
npm run stack:stop        # stops exactly what stack:start started, child processes included
```

**macOS / Linux:**

```bash
docker compose up -d postgres redis
(cd api && mvn -q package -DskipTests) && (cd web && npm ci && npm run build)
cd e2e && npm ci
npm run stack:start
npm test
npm run stack:stop
```

While the stack is up you can also run `node ../load/run.mjs` (the staged load test; report in
`load/last-report.md`) and `npm run screenshots` (refreshes `docs/screenshots` from a demo sandbox).
`npm run stack:status` shows what's running.

Screenshots of each spec, failures included, are in `e2e/.run/screenshots`; the processes' logs in `e2e/.run/logs`.

**How the stack is managed.** `e2e/support/stack.mjs` refuses to start if any of its ports is taken, the database
or Redis isn't answering, or the API jar (`rentora-api-<version in api/pom.xml>.jar`) or web build is older than its
source code, and says what to do. It records the processes it starts in `e2e/.run/stack.json`. `stop`
ends each of those process trees (`taskkill /T` on Windows, the process group elsewhere), and only those: it checks
each one's command line first, so a reused process ID is never killed, and it reports any port still held by
another program instead of killing it. If a process exits while starting, the stack is stopped and the end of its
log is shown. `e2e/support/start-stack.sh` and `stop-stack.sh` still work and call the same script.

**Settings.** The specs read `E2E_BASE_URL` (default `http://localhost:3000`), `E2E_API_URL`
(`http://localhost:8081`) and `CHROME_PATH`. The demo and PWA specs can also run against a deployed copy behind the
web proxy (`E2E_BASE_URL=https://… E2E_API_URL=https://… node run.mjs 12 13`; in PowerShell set them with `$env:`
first). The other specs sign in with codes from the local email catcher, and the demo spec's "no email sent" check is
only meaningful against it, so they need the local stack.

**Troubleshooting**

| Symptom | Cause and fix |
|---|---|
| `Port 1025 already in use` | Mailpit from `docker compose up -d` is running: `docker compose stop mailpit` |
| `Port 8081` or `3000 already in use` | `mvn spring-boot:run` or `npm run dev` is still running; stop it |
| `The test stack is already running` | `npm run stack:stop`, then start again |
| `Chrome not found` | Set `CHROME_PATH`, e.g. `$env:CHROME_PATH = "C:\Program Files\Google\Chrome\Application\chrome.exe"` |
| `Java … needs Java 21` | Set `JAVA_HOME` to a JDK 21 for this terminal (see above); the script prefers `JAVA_HOME` over `PATH` |
| `The API jar is older than the API's source code` (or the web build) | You pulled or edited code since building: rebuild as the message says. Testing an old build gives misleading failures |
| A spec fails | Its screenshot is in `e2e/.run/screenshots/fail-*.png`; the API log is `e2e/.run/logs/api.log`, whose first lines name the jar and version that ran |

## Design system

The web app uses the **Calm Ledger** theme: warm ivory paper, deep navy ink, muted sage accents, Fraunces for display type and Inter for UI text (both self-hosted via Fontsource). Tokens live in `web/src/app/globals.css`; shared components in `web/src/components/ui`.
