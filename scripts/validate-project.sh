#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

command -v java >/dev/null || { echo "Java is required" >&2; exit 1; }
command -v mvn >/dev/null || { echo "Maven 3.9+ is required" >&2; exit 1; }
command -v npm >/dev/null || { echo "Node.js/npm is required" >&2; exit 1; }
command -v docker >/dev/null || { echo "Docker Desktop is required" >&2; exit 1; }

java -version 2>&1 | grep -q 'version "21' || {
  echo "JDK 21 must be active" >&2
  exit 1
}

cd "$ROOT"
mvn --batch-mode clean test

cd "$ROOT/frontend"
npm ci --no-audit --no-fund
npm test
npm run build

cd "$ROOT"
docker compose config --quiet

echo "SeatSure validation passed"
