#!/usr/bin/env bash
# Starts everything the browser tests need, against an already running PostgreSQL and Redis:
# the email catcher, a stand-in AI provider, the API (built jar) and the web app (built with `npm run build`).
# Usage: e2e/support/start-stack.sh        then: cd e2e && npm test        then: e2e/support/stop-stack.sh
set -euo pipefail
E2E="$(cd "$(dirname "$0")/.." && pwd)"
ROOT="$(cd "$E2E/.." && pwd)"
WORK="${E2E_WORK_DIR:-$E2E/.run}"
mkdir -p "$WORK/photos" "$WORK/logs"
: > "$WORK/mail.log"
: > "$WORK/ai-requests.log"
export E2E_WORK_DIR="$WORK"

start() { # name, command...
  local name=$1; shift
  nohup "$@" > "$WORK/logs/$name.log" 2>&1 &
  echo $! > "$WORK/$name.pid"
}

start smtp python3 "$E2E/support/smtp.py"
start fake-ai python3 "$E2E/support/fake_ai.py"

JAR=$(ls -t "$ROOT"/api/target/rentora-api-*.jar | grep -v plain | head -1)  # the newest, if an older version is still there
(
  export RENTORA_COOKIE_SECURE=false RENTORA_STORAGE_ROOT="$WORK/photos" MAIL_HOST=127.0.0.1 MAIL_PORT=1025
  # The whole suite logs in more people from one IP than production allows in 15 minutes.
  export RENTORA_AUTH_OTP_REQUESTSPERIP=1000 RENTORA_AUTH_OTP_VERIFICATIONSPERIP=1000
  export RENTORA_ADMIN_EMAILS="${E2E_ADMIN_EMAIL:-admin@rentora.e2e}"
  export RENTORA_METRICS_TOKEN="e2e-metrics-token-0123456789abcdef0123"
  export RENTORA_DEMO_ENABLED=true RENTORA_DEMO_PER_IP_PER_HOUR=100
  export RENTORA_AI_PROVIDER=OPENAI_COMPATIBLE RENTORA_AI_BASE_URL=http://127.0.0.1:5600/v1
  export RENTORA_AI_API_KEY=fake-key RENTORA_AI_MODEL=fake-gemini RENTORA_AI_PROVIDER_NAME="Fake Gemini"
  start api java -jar "$JAR"
)

(cd "$ROOT/web" && export API_PROXY_TARGET="${E2E_API_URL:-http://localhost:8081}" && start web npx next start -p 3000)

for i in $(seq 1 90); do
  if curl -fs http://localhost:8081/actuator/health/readiness > /dev/null && curl -fs -o /dev/null http://localhost:3000/; then
    echo "Stack is up (logs in $WORK/logs)"
    exit 0
  fi
  sleep 2
done
echo "Stack didn't start in time; see $WORK/logs" >&2
tail -n 40 "$WORK/logs/api.log" >&2 || true
exit 1
