#!/usr/bin/env bash
# Kept for existing habits and CI; the cross-platform script is stack.mjs (works in PowerShell too).
exec node "$(dirname "$0")/stack.mjs" start
