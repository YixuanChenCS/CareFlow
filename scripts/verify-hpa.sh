#!/usr/bin/env bash
# Run only against a disposable/staging CareFlow cluster with Metrics Server available.
set -euo pipefail
namespace="${1:-careflow}"
kubectl -n "$namespace" top pods
before=$(kubectl -n "$namespace" get deployment api-gateway -o jsonpath='{.spec.replicas}')
load="careflow-hpa-load-$(date +%s)"
trap 'kubectl -n "$namespace" delete pod "$load" --ignore-not-found --wait=false >/dev/null' EXIT
kubectl -n "$namespace" run "$load" --image=busybox:1.36 --restart=Never -- sh -c '
  i=0
  while [ "$i" -lt 32 ]; do
    (while true; do wget -q -O /dev/null http://api-gateway:4004/auth/login || true; done) &
    i=$((i+1))
  done
  wait
'
for ((i=0; i<60; i++)); do
  current=$(kubectl -n "$namespace" get deployment api-gateway -o jsonpath='{.status.readyReplicas}')
  kubectl -n "$namespace" get hpa api-gateway
  if [ "${current:-0}" -gt "$before" ]; then
    echo "PASS gateway ready replicas increased from $before to $current"
    exit 0
  fi
  sleep 5
done
echo "FAIL: No observed HPA scale-out. Inspect CPU metrics, limits, load and HPA conditions." >&2
exit 1
