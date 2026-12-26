# PayFlow — Event-Driven Payment Processing System

A subscription payment processor built to production standards: it accepts
payment requests over a REST API, processes them asynchronously through
Kafka, and guarantees a customer is never charged twice for the same
billing cycle — even when clients retry, events are redelivered, or the
payment gateway goes down.

## Why this project exists

Recurring subscription payments arrive in bursts, gateway calls are slow
and unreliable, and double-charging a customer is the one failure that
must never happen. PayFlow is built around that constraint.

## Design highlights

- **Idempotency keys** with a database unique constraint as the final
  guard against double-charge; same key + different payload is rejected
  with 409.
- **Transactional outbox** so a payment and its Kafka event are written
  atomically — no "saved but event lost".
- **Status transition as claim** (`CREATED → PROCESSING` conditional
  update) giving exactly-once *effect* on top of Kafka's at-least-once
  delivery.
- **Retry topics with exponential backoff + jitter**, then a dead-letter
  queue for manual replay — poison messages never block a partition.
- **Circuit breaker** (Resilience4j) around the gateway, **Redis token
  bucket** rate limiting per customer.
- **Modular monolith first** — clean package seams so the processor can
  be split into its own service when scale demands it.

Every decision, including why the alternatives were *not* chosen, is
documented in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Documents

- [Requirements](docs/REQUIREMENTS.md) — what we are building and why
- [Architecture](docs/ARCHITECTURE.md) — design decisions and trade-offs
- [Plan](docs/PLAN.md) — phase-wise build plan

## Status

Phase 1 (walking skeleton) complete: Spring Boot 3 on Java 21,
PostgreSQL/Redis/Kafka via Docker Compose, Flyway migrations, API-key
auth, and idempotent `POST /payments` + `GET /payments/{id}`.
Phase 2 (Kafka processing + transactional outbox) is next.

## Tech stack (planned)

Java 21 · Spring Boot 3 · PostgreSQL · Kafka · Redis · Flyway ·
Resilience4j · JUnit 5 · Mockito · Testcontainers · Docker Compose
