#!/usr/bin/env zsh
set -euo pipefail

cd "$(dirname "$0")"

PAPER_JAR="paper.jar"

if [[ ! -f "$PAPER_JAR" ]]; then
  echo "Missing $PAPER_JAR in $(pwd)"
  echo "Download a Paper jar (e.g. 1.21.4) and save it as server/paper.jar"
  exit 1
fi

JAVA_OPTS=${JAVA_OPTS:-"-Xms1G -Xmx2G"}

exec java ${(z)JAVA_OPTS} -jar "$PAPER_JAR" --nogui
