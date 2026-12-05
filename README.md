# CareFlow

A six-service patient management platform built with Java, C++, gRPC/Protobuf, Kafka, Pub/Sub, PostgreSQL and Redis.

- **Services:** authentication, patient records, billing, appointments, analytics and API gateway.
- **C++ proxy:** asynchronous TCP forwarding, load balancing and health-based failover.
- **Infrastructure:** Docker for local development; Terraform and Kubernetes configuration for GKE.

## Run locally

Requires Java 21, Docker, CMake, Boost, a C++17 compiler and Python 3.

```bash
for service in auth-service patient-service billing-service appointment-service analytics-service api-gateway; do
  (cd "$service" && ./mvnw -DskipTests package) || break
done

cmake -S network-proxy -B network-proxy/build
cmake --build network-proxy/build

bash scripts/start-local.sh
```

Gateway: `http://localhost:4004`. To enable the Pub/Sub emulator, start with `CAREFLOW_PUBSUB_ENABLED=true bash scripts/start-local.sh`.

## Test and stop

```bash
ctest --test-dir network-proxy/build --output-on-failure
(cd patient-service && ./mvnw test)
python3 scripts/verify-local-flow.py

bash scripts/stop-local.sh
docker compose -f docker-compose.local.yml --profile pubsub down
```

GCP configuration lives in `infrastructure/gcp/` and `deploy/k8s/`. Actual GKE deployment and HPA scaling remain unverified.
