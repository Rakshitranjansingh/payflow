# PayFlow — Project Plan

## Virtual Team
| Role | Who | Responsibility |
|---|---|---|
| Product Owner / Tech Lead | Rakshit | Requirements, priorities, design decisions, final review |
| Architect + Senior Dev | Laddoo | Architecture docs, code, tests, explaining every decision |
| Reviewer | Rakshit | Ask "why?" on every choice; nothing merges unexplained |

## Phases
### Phase 0 — Planning (today)
- [x] Requirements document
- [x] Architecture document with design decisions
- [ ] Repo created on GitHub (Rakshit) and docs pushed

### Phase 1 — Walking Skeleton (Day 1)
- Spring Boot 3 app, Java 17, Maven
- Docker Compose: PostgreSQL, Redis, Kafka
- POST /payments + GET /payments/{id}, validation, API key filter
- Flyway migrations for payments/payment_events/outbox tables

### Phase 2 — Async Core (Day 2)
- Transactional outbox + relay to Kafka
- Consumer with claim-based processing + simulated gateway
- Status lifecycle + payment-events topic

### Phase 3 — Reliability (Day 3)
- Retry topics with backoff + DLQ
- Circuit breaker around gateway
- Redis rate limiting

### Phase 4 — Proof (Day 4)
- Unit tests (JUnit 5 + Mockito), integration test (Testcontainers)
- Duplicate-request and gateway-outage failure tests
- Load test (k6 or JMeter), record TPS + p99

### Phase 5 — Showcase (Day 5)
- README: architecture diagram, how to run, design decisions, numbers
- Resume bullet + 2-minute interview story
- Mock Q&A: "why Kafka?", "how exactly-once?", "what breaks first at 10x?"

## Working Agreement
- Small commits, each with a clear message.
- Every phase ends with Rakshit explaining the design back in his own words.
- No feature without a requirement; no requirement without a test.
