#!/usr/bin/env zsh
set -euo pipefail

cd "$(dirname "$0")"

PAPER_JAR="paper.jar"
PID_FILE="server.pid"

if [[ ! -f "$PAPER_JAR" ]]; then
  echo "Missing $PAPER_JAR in $(pwd)"
  exit 1
fi

JAVA_OPTS=${JAVA_OPTS:-"-Xms1G -Xmx2G"}

# Start in background so the script returns immediately.
nohup java ${(z)JAVA_OPTS} -jar "$PAPER_JAR" --nogui > server.log 2>&1 &
echo $! > "$PID_FILE"

echo "Server started (pid=$(cat "$PID_FILE"))"
echo "Logs: $(pwd)/server.log"
