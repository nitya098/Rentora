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

```bash
cd api && mvn verify -Dit.test=OpenApiContractIT -Drentora.openapi.update=true   # contract/openapi.json
cd web && npm run api:types                                                      # src/lib/api/schema.ts
```

## Adding a table

Tables that hang off a tenancy must also be cleared by `SandboxPurge` (the demo clean-up). `DemoFlowIT` fails if a
demo sandbox leaves a row behind in any table, so CI catches a forgotten one.

## Tests

```bash
cd api && mvn test      # unit and web-layer tests, no Docker needed
cd api && mvn verify    # also integration tests against real Postgres and Redis (needs Docker)
                        # set RENTORA_TEST_S3_ENDPOINT to also test the S3 adapter against an emulator
cd web && npm run api:check && npm run lint && npm run typecheck && npm test && npm run build
```

Browser tests and the load test run against the built API and web app (needs Postgres, Redis, Chrome, Python with `aiosmtpd`):

```bash
cd api && mvn -q package -DskipTests && cd ../web && npm run build && cd ..
e2e/support/start-stack.sh            # email catcher, stand-in AI, API on :8081, web on :3000
cd e2e && npm ci && npm test          # 13 specs incl. accessibility, demo and PWA, about 6 minutes; screenshots in e2e/.run/screenshots
node screenshots.mjs                  # refresh docs/screenshots from a demo sandbox
node ../load/run.mjs                  # staged load test; report in load/last-report.md
../e2e/support/stop-stack.sh
```

The browser tests read `E2E_BASE_URL` (default `http://localhost:3000`), `E2E_API_URL` (`http://localhost:8081`) and
`CHROME_PATH` (`/usr/bin/google-chrome`), so they can also run against a deployed copy behind the web proxy:
`E2E_BASE_URL=https://… E2E_API_URL=https://… node run.mjs 12 13`. The other specs sign in with codes from the local
email catcher, and the demo spec's "no email sent" check is only meaningful against it, so they need the local stack.

No Docker? Point the integration tests at running Postgres and Redis instead (use a throwaway database):

```powershell
$env:RENTORA_TEST_EXTERNAL = "true"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5433/rentora_test"
$env:REDIS_URL = "redis://localhost:6379"
cd api; mvn verify
```

## Design system

The web app uses the **Calm Ledger** theme: warm ivory paper, deep navy ink, muted sage accents, Fraunces for display type and Inter for UI text (both self-hosted via Fontsource). Tokens live in `web/src/app/globals.css`; shared components in `web/src/components/ui`.
