#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
for module in catalog sync analytics library; do
  if [[ ! -f "$module/target/$module-1.0.0.jar" ]]; then
    echo "Run mvn clean verify in this directory first." >&2
    exit 1
  fi
done
mkdir -p data/logs
pids=()
cleanup() {
  for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done
  wait || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM
for module in catalog sync analytics library; do
  java -Xmx256m -jar "$module/target/$module-1.0.0.jar" > "data/logs/$module.log" 2>&1 &
  pids+=("$!")
done
echo "Starting Playmark at http://localhost:8080"
echo "Logs are in data/logs. Press Ctrl+C to stop these services."
while true; do
  for pid in "${pids[@]}"; do
    if ! kill -0 "$pid" 2>/dev/null; then
      echo "A service stopped. Check data/logs for its startup error." >&2
      exit 1
    fi
  done
  sleep 2
done
