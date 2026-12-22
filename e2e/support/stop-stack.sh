#!/usr/bin/env bash
# Stops what start-stack.sh started.
E2E="$(cd "$(dirname "$0")/.." && pwd)"
WORK="${E2E_WORK_DIR:-$E2E/.run}"
for name in web api fake-ai smtp; do
  if [ -f "$WORK/$name.pid" ]; then
    kill "$(cat "$WORK/$name.pid")" 2>/dev/null || true
    rm -f "$WORK/$name.pid"
  fi
done
# `npx next start` runs the server as a child process.
pkill -f "next-server" 2>/dev/null || true
echo "Stopped"
