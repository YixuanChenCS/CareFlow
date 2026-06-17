#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ -d .pids ]; then
  for pidfile in .pids/*.pid; do
    [ -e "$pidfile" ] || continue

    name="$(basename "$pidfile" .pid)"
    pid="$(cat "$pidfile")"

    if kill -0 "$pid" 2>/dev/null; then
      echo "Stopping $name pid=$pid"
      kill "$pid" || true
    fi

    rm -f "$pidfile"
  done
fi

echo "Stopping any leftover service ports..."
for p in 4000 4001 4004 4005 4006 9001; do
  pids=$(lsof -ti tcp:$p || true)
  if [ -n "$pids" ]; then
    echo "Killing port $p: $pids"
    kill -9 $pids || true
  fi
done

echo "Stopped local Java services."
echo "Docker infra is still running. To stop Redis/Kafka/Postgres:"
echo "  docker compose -f docker-compose.local.yml down"
