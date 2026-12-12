#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
docker compose up -d --build --wait
docker compose --profile test run --rm checks normal
docker compose stop analytics
trap 'docker compose start analytics >/dev/null' EXIT
docker compose --profile test run --rm checks pause
docker compose up -d --wait analytics
trap - EXIT
docker compose --profile test run --rm checks resume
