#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p logs
for module in auth-service billing-service patient-service appointment-service analytics-service api-gateway; do
  echo "Testing $module"
  (cd "$module" && mvn -q test) > "logs/tests-$module.log" 2>&1 || {
    tail -60 "logs/tests-$module.log"
    exit 1
  }
done
