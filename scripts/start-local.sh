#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

mkdir -p logs .pids

if [ -f .env.local ]; then
  source .env.local
fi

if [ -z "${JWT_SECRET:-}" ]; then
  JWT_SECRET="$(openssl rand 32 | base64)"
  cat > .env.local <<ENV
export JWT_SECRET='$JWT_SECRET'
ENV
  echo "Generated JWT_SECRET and saved to .env.local"
fi

echo "Starting infrastructure..."
PROXY_BINARY="${CAREFLOW_PROXY_BINARY:-$ROOT/network-proxy/build/careflow-proxy}"
if [ ! -x "$PROXY_BINARY" ]; then
  echo "Build the C++ proxy first (see README.md). Missing executable: $PROXY_BINARY" >&2
  exit 1
fi
docker compose -f docker-compose.local.yml up -d --wait
ANALYTICS_PROFILE=default
if [ "${CAREFLOW_PUBSUB_ENABLED:-false}" = "true" ]; then
  docker compose -f docker-compose.local.yml --profile pubsub up -d pubsub-emulator
  python3 scripts/init-pubsub-emulator.py
  ANALYTICS_PROFILE=pubsub
fi

start_service() {
  name="$1"
  shift

  pidfile=".pids/${name}.pid"
  logfile="logs/${name}.log"

  if [ -f "$pidfile" ] && kill -0 "$(cat "$pidfile")" 2>/dev/null; then
    echo "Already running: $name pid=$(cat "$pidfile")"
    return
  fi

  echo "Starting $name -> $logfile"
  nohup env "$@" > "$logfile" 2>&1 &
  echo $! > "$pidfile"
  sleep 1
}

start_service billing-service \
  SPRING_PROFILES_ACTIVE=postgres \
  SPRING_KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
  java -jar billing-service/target/billing-service-0.0.1-SNAPSHOT.jar

start_service billing-proxy "$PROXY_BINARY" 9000 127.0.0.1:9001

start_service auth-service \
  SPRING_PROFILES_ACTIVE=local,postgres \
  SPRING_SQL_INIT_MODE=always \
  JWT_SECRET="$JWT_SECRET" \
  java -jar auth-service/target/auth-service-0.0.1-SNAPSHOT.jar \
  --jwt.secret="$JWT_SECRET"

start_service patient-service \
  SPRING_PROFILES_ACTIVE=postgres \
  SPRING_KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
  BILLING_SERVICE_ADDRESS=localhost \
  BILLING_SERVICE_GRPC_PORT=9000 \
  java -jar patient-service/target/patient-service-0.0.1-SNAPSHOT.jar

start_service analytics-service \
  SPRING_PROFILES_ACTIVE="$ANALYTICS_PROFILE" \
  PUBSUB_EMULATOR_HOST="${PUBSUB_EMULATOR_HOST:-localhost:8085}" \
  SPRING_KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
  java -jar analytics-service/target/analytics-service-0.0.1-SNAPSHOT.jar

start_service appointment-service \
  SPRING_KAFKA_BOOTSTRAP_SERVERS=localhost:9092 \
  SPRING_DATASOURCE_URL=jdbc:postgresql://127.0.0.1:5433/db \
  SPRING_DATASOURCE_USERNAME=admin_user \
  SPRING_DATASOURCE_PASSWORD=password \
  SPRING_SQL_INIT_MODE=never \
  SPRING_JPA_HIBERNATE_DDL_AUTO=update \
  SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.PostgreSQLDialect \
  JAVA_TOOL_OPTIONS="-Djava.net.useSystemProxies=false -DsocksProxyHost= -Dhttp.proxyHost= -Dhttps.proxyHost=" \
  java -jar appointment-service/target/appointment-service-0.0.1-SNAPSHOT.jar

start_service api-gateway \
  java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar \
  --spring.config.location=file:./gateway-local.yml

echo
echo "All services started in background."
echo
echo "Check logs:"
echo "  tail -f logs/auth-service.log"
echo "  tail -f logs/patient-service.log"
echo "  tail -f logs/api-gateway.log"
echo
echo "Check ports:"
echo "  lsof -iTCP -sTCP:LISTEN | grep -E '4000|4001|4004|4005|4006|9001'"
