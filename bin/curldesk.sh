#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
JAR="$ROOT/target/curldesk-0.1.2-all.jar"
if [[ ! -f "$JAR" ]]; then
  printf '%s\n' "Build CurlDesk first: cd \"$ROOT\" && mvn clean package" >&2
  exit 1
fi
JAVA=java
if [[ -n "${JAVA_HOME:-}" ]]; then JAVA="$JAVA_HOME/bin/java"; fi
exec "$JAVA" -jar "$JAR" "$@"
