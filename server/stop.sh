#!/usr/bin/env zsh
set -euo pipefail

cd "$(dirname "$0")"

PID_FILE="server.pid"

if [[ ! -f "$PID_FILE" ]]; then
  echo "No PID file at $(pwd)/$PID_FILE (server not started via start.sh?)"
  exit 0
fi

pid=$(cat "$PID_FILE" || true)
if [[ -z "${pid:-}" ]]; then
  echo "PID file is empty; removing"
  rm -f "$PID_FILE"
  exit 0
fi

if ! kill -0 "$pid" 2>/dev/null; then
  echo "Server process not running (pid=$pid); removing PID file"
  rm -f "$PID_FILE"
  exit 0
fi

echo "Stopping server (pid=$pid)"
kill "$pid"

# Wait up to ~20s for graceful stop
for _ in {1..40}; do
  if kill -0 "$pid" 2>/dev/null; then
    sleep 0.5
  else
    break
  fi
done

if kill -0 "$pid" 2>/dev/null; then
  echo "Server still running; forcing stop"
  kill -9 "$pid" || true
fi

rm -f "$PID_FILE"
echo "Stopped"
