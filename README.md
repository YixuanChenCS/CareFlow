# CareFlow

CareFlow is a microservices-based patient management demo system built with Spring Boot. It combines authentication, patient records, appointment scheduling, API gateway routing, Kafka-based event flow, gRPC communication, and a small local infrastructure setup for end-to-end development.

This repository is organized as multiple independent Maven modules rather than a single root multi-module build. Each service has its own Maven Wrapper, so commands should be run from the corresponding module directory.

## Overview

CareFlow includes:

- `auth-service`: issues and validates JWT tokens
- `patient-service`: manages patient records and publishes patient-related events
- `billing-service`: exposes a gRPC endpoint used by `patient-service`
- `appointment-service`: stores appointments and caches patient data from Kafka events
- `analytics-service`: consumes patient events for analytics/logging
- `api-gateway`: entry point for auth and patient APIs, with JWT validation and rate limiting
- `integration-tests`: Rest Assured tests covering login, protected routes, and rate limiting
- `infrastructure`: AWS CDK-related module
- `monitoring`: Prometheus configuration

## Highlights

- End-to-end auth flow through an API gateway using JWT validation and route-level protection
- Event-driven patient lifecycle with Kafka consumers in multiple downstream services
- Mixed service-to-service communication using both REST and gRPC
- Local developer workflow with Docker-backed infrastructure plus background service scripts
- Independent Maven modules with wrapper support for reproducible setup in each service
- Integration tests covering login, protected endpoints, and gateway rate limiting

## Tech Stack

- Java 21 runtime tested locally
- Spring Boot
- Spring Data JPA
- Spring Cloud Gateway
- Spring Security + JWT
- Kafka
- gRPC + Protocol Buffers
- Redis
- PostgreSQL
- H2
- Docker Compose
- Maven Wrapper

## Repository Layout

```text
CareFlow/
├── analytics-service/
├── api-gateway/
├── api-requests/
├── appointment-service/
├── auth-service/
├── billing-service/
├── grpc-requests/
├── infrastructure/
├── integration-tests/
├── monitoring/
├── patient-service/
├── docker-compose.local.yml
├── gateway-local.yml
└── scripts/
```

## Local Architecture

### Service Ports

| Component | Port | Notes |
| --- | --- | --- |
| `patient-service` | `4000` | REST API |
| `billing-service` | `4001` | Internal HTTP app port |
| `api-gateway` | `4004` | Main entry point for client requests |
| `auth-service` | `4005` | Login and token validation |
| `appointment-service` | `4006` | Appointment queries |
| `billing-service` gRPC | `9001` | Used by `patient-service` |
| Redis | `6379` | Used by gateway rate limiting |
| Kafka | `9092` | Local event bus |
| PostgreSQL | `5433` | Used by `appointment-service` locally |

### Main Request Flow

1. Client logs in through `api-gateway` at `POST /auth/login`.
2. `auth-service` returns a JWT token.
3. Protected patient requests go through `api-gateway`.
4. Gateway validates the JWT by calling `auth-service`.
5. `patient-service` handles CRUD operations.
6. `patient-service` publishes `patient.created` and `patient.updated` events to Kafka and calls `billing-service` over gRPC.
7. `appointment-service` and `analytics-service` consume patient events from Kafka.

## Prerequisites

Install these before running locally:

- Git
- Docker Desktop
- JDK 21

You do not need a separate Maven installation if you use each module's `./mvnw`.

## Build

Because this repository does not use a root aggregator `pom.xml`, build each module separately.

```bash
cd auth-service && ./mvnw -DskipTests package
cd ../patient-service && ./mvnw -DskipTests package
cd ../billing-service && ./mvnw -DskipTests package
cd ../analytics-service && ./mvnw -DskipTests package
cd ../appointment-service && ./mvnw -DskipTests package
cd ../api-gateway && ./mvnw -DskipTests package
cd ..
```

The local startup script runs the built JARs from each module's `target/` directory, so this packaging step is required before `scripts/start-local.sh`.

## Run Locally

### Start the stack

```bash
bash scripts/start-local.sh
```

This script:

- starts Redis, Kafka, and PostgreSQL via `docker-compose.local.yml`
- starts the Spring Boot services in the background
- writes logs into `logs/`
- stores process IDs in `.pids/`

### Stop the stack

```bash
bash scripts/stop-local.sh
```

To also stop Docker infrastructure:

```bash
docker compose -f docker-compose.local.yml down
```

## Local Configuration Notes

- `auth-service` is started with the `local` profile by `scripts/start-local.sh`
- a local demo login is seeded for integration testing in the `local` profile
- `patient-service` runs locally with H2
- `appointment-service` runs locally with PostgreSQL on port `5433`
- `api-gateway` uses `gateway-local.yml` for localhost routing

## Testing

### Service-level tests

Run tests inside any module:

```bash
cd appointment-service
./mvnw test
```

```bash
cd api-gateway
./mvnw test
```

### Integration tests

Start the local stack first, then run:

```bash
cd integration-tests
./mvnw test
```

The integration tests expect:

- `api-gateway` on `localhost:4004`
- a working local auth flow
- the demo local test user to be available

## API and Request Samples

Example request files are included for local manual testing:

- `api-requests/auth-service/login.http`
- `api-requests/auth-service/validate.http`
- `api-requests/patient-service/get-patients.http`
- `api-requests/patient-service/create-patient.http`
- `grpc-requests/billing-service/create-billing-account.http`

## API Docs

Useful local endpoints:

- Gateway entrypoint: `http://localhost:4004`
- Auth API docs route: `http://localhost:4004/api-docs/auth`
- Patient API docs route: `http://localhost:4004/api-docs/patients`

## Monitoring

Prometheus config is available under `monitoring/`.

- `monitoring/prometheus.yml`: local target setup
- `monitoring/prometheus-prod.yml`: production-style target example

`patient-service` exposes Prometheus metrics through Spring Actuator.

## Troubleshooting

- If `start-local.sh` fails, confirm the service JARs already exist in each module's `target/` directory.
- If integration tests return `401`, restart the stack and verify `auth-service` is running under the `local` profile.
- If ports are already occupied, run `bash scripts/stop-local.sh` and retry.
- If Docker services are not available, make sure Docker Desktop is running.

