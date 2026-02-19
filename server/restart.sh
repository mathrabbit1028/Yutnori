#!/usr/bin/env zsh
set -euo pipefail

cd "$(dirname "$0")"

PID_FILE="server.pid"

if [[ -f "$PID_FILE" ]]; then
  old_pid=$(cat "$PID_FILE" || true)
  if [[ -n "${old_pid:-}" ]] && kill -0 "$old_pid" 2>/dev/null; then
    echo "Stopping server (pid=$old_pid)"
    kill "$old_pid"
    # Wait up to ~20s
    for _ in {1..40}; do
      if kill -0 "$old_pid" 2>/dev/null; then
        sleep 0.5
      else
        break
      fi
    done
    if kill -0 "$old_pid" 2>/dev/null; then
      echo "Server still running; forcing stop"
      kill -9 "$old_pid" || true
    fi
  fi
  rm -f "$PID_FILE"
fi

./start.sh
