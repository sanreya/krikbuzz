#!/usr/bin/env bash
set -euo pipefail

PORT=18080 java -jar /app/app.jar &
backend_pid=$!
caddy run --config /app/Caddyfile --adapter caddyfile &
gateway_pid=$!

cleanup() {
    kill "$backend_pid" "$gateway_pid" 2>/dev/null || true
    wait "$backend_pid" "$gateway_pid" 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 143' TERM
trap 'exit 130' INT
wait -n "$backend_pid" "$gateway_pid"
