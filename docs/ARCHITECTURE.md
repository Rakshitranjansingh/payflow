# PayFlow — Architecture

## Overview
```
Client ──POST /payments (Idempotency-Key)──▶ Payment API (Spring Boot)
                                                  │ 1. validate + rate limit (Redis)
                                                  │ 2. save payment (PostgreSQL, unique idempotency key)
                                                  │ 3. publish event (Kafka: payment-requests)
                                                  ▼
                                             202 Accepted
Kafka payment-requests ──▶ Payment Processor (consumer)
                              │ claim payment (DB status transition, optimistic lock)
                              │ call gateway (simulated, circuit breaker)
                              ├─ success ─▶ status SUCCEEDED, publish payment-events
                              ├─ transient fail ─▶ retry topic (backoff) ─▶ DLQ after 3
                              └─ permanent fail ─▶ status FAILED, publish payment-events
Client ──GET /payments/{id}──▶ Payment API ──▶ PostgreSQL
```

## Key Design Decisions (and why)

> Interview note: for every decision below, the interviewer will ask
> "why not the alternative?" The **Why not** line under each decision is
> that answer. Learn the trade-off, not just the choice.

1. **Async processing with Kafka** — gateway latency/failure must not
   block or break the API. Kafka absorbs bursts and outages.
   - **Why not synchronous REST (call gateway inside POST)?** The client
     would wait on the slowest, least reliable dependency. A gateway
     outage becomes *our* outage, threads pile up waiting, and a client
     timeout leaves the payment state unknown — did it charge or not?
   - **Why not RabbitMQ / SQS?** Both are fine queues, but Kafka gives us
     a replayable event log (reprocess from an offset after a bug),
     per-key ordering for a customer's payments, and it is the stack the
     target teams (Alexa Subscriptions, payments orgs) actually run.
     SQS also has no ordering guarantee in standard queues and a 14-day
     retention cap.
   - **Why not just poll the DB (status = CREATED)?** Works at tiny scale,
     but polling adds DB load and latency, and every new consumer means
     another poller. Kafka decouples producers from consumers.

2. **Idempotency key with DB unique constraint** — the database, not
   application checks, is the final guard against double-charge.
   Race conditions are resolved by the constraint, not by hope.
   - **Why not check-then-insert in code (`if exists, return`)?** Two
     concurrent retries both pass the check before either inserts —
     classic race condition, double charge. The unique constraint makes
     the database the single arbiter; the loser gets a constraint
     violation and we return the winner's payment.
   - **Why not a Redis lock / in-memory set of seen keys?** Redis can
     evict or lose data on failover, and an in-memory set dies on restart
     and doesn't work across multiple app instances. The payment row
     itself must be the record — it survives everything the payment does.
   - **Why store a payload hash too?** Same key + same payload = safe
     retry, return the original. Same key + *different* payload = client
     bug, reject with 409 instead of silently returning a payment for a
     different amount. (Hash collision is practically impossible with
     SHA-256, and we also compare the key fields on replay.)

3. **Transactional outbox pattern** — payment row and outgoing event are
   written in one DB transaction; a relay publishes to Kafka. Prevents
   "saved but event lost" and "event sent but not saved".
   - **Why not save to DB, then publish to Kafka (dual write)?** If the
     app crashes between the two writes, the payment exists but no event
     ever fires — money stuck in CREATED forever. Reverse the order and
     an event fires for a payment that was never saved. There is no safe
     order; the outbox makes both writes one atomic transaction.
   - **Why not a distributed transaction (2PC/XA) across DB + Kafka?**
     Kafka doesn't participate in XA, and 2PC blocks on coordinator
     failure and kills throughput. The industry answer is outbox +
     at-least-once + idempotent consumer, not 2PC.
   - **Why a polling relay, not CDC (Debezium)?** CDC is the scale-up
     path (lower latency, no polling queries), but it adds Kafka Connect
     and Debezium operations. A polling relay is ~50 lines and enough for
     this scale; we document CDC as the evolution, which shows we know
     both.

4. **Status transition as claim** — consumer moves CREATED → PROCESSING
   with a conditional update; if another consumer already claimed it,
   the update affects 0 rows and the duplicate event is ignored.
   This gives exactly-once effect on top of Kafka's at-least-once delivery.
   - **Why not rely on Kafka exactly-once (transactions)?** Kafka
     transactions guarantee exactly-once *within Kafka* (consume-transform-
     produce). Our side effect is outside Kafka — a gateway call and a DB
     update — so Kafka EOS cannot protect it. The claim in the DB can.
   - **Why not a distributed lock (Redis/ZooKeeper) per payment?** Locks
     add a failure mode (lock holder dies, lock expires mid-processing,
     two processors run anyway) and another system to operate. The
     conditional UPDATE is atomic, already in the DB we trust, and the
     status doubles as an audit trail.
   - **Why not a separate processed-events dedup table?** That is a valid
     pattern, but here the payment row already carries state, so the
     status transition does the same job with one less table and one less
     write. (If events had no natural state row, dedup table would win.)

5. **Retry topic + DLQ** — poison messages must not block the partition.
   Exponential backoff via delayed retry topics; DLQ for manual replay.
   - **Why not retry inside the consumer (sleep and try again)?** The
     consumer stops reading its partition while sleeping — one bad payment
     blocks every payment behind it (head-of-line blocking), and a long
     sleep can trigger a consumer-group rebalance.
   - **Why not retry forever?** A permanently failing payment (bad data,
     closed account) would loop forever, burning resources and hiding a
     real problem. Bounded retries + DLQ makes failures visible and
     replayable after a fix.
   - **Why exponential backoff with jitter, not fixed delay?** Fixed delay
     means all failed payments retry in a synchronised wave and can knock
     the recovering gateway down again (retry storm). Backoff + jitter
     spreads the load. Trade-off: a payment may succeed a few seconds
     later than strictly necessary — acceptable for subscription billing.

6. **Circuit breaker (Resilience4j)** around the gateway — fail fast
   when the gateway is down instead of exhausting threads.
   - **Why not just a timeout + retry?** During a 10-minute gateway outage,
     every attempt still waits for the full timeout, tying up threads and
     connections. The breaker detects the failure pattern and fails in
     milliseconds, so events go to retry quickly and the system stays
     responsive. Retry handles *transient* failure; the breaker handles
     *sustained* failure.
   - **Why Resilience4j, not Hystrix?** Hystrix is in maintenance mode
     (Netflix stopped active development); Resilience4j is the current
     standard and integrates cleanly with Spring Boot 3.

7. **Redis rate limiting** — token bucket per customer; protects the
   system and demonstrates a real Redis use case beyond caching.
   - **Why not an in-memory counter per instance?** With multiple app
     instances, each counts separately — the real limit becomes
     limit × instances, and limits reset on every deploy. Redis gives one
     shared, atomic counter (INCR/Lua script).
   - **Why not count in PostgreSQL?** A DB write per API request adds load
     and latency to the system of record for something that is allowed to
     be approximate. Rate limiting can tolerate small inaccuracy; payment
     records cannot. Redis is built for exactly this.
   - **Why token bucket, not fixed window?** Fixed windows allow 2× the
     limit across a window boundary (burst at 0:59 and 1:00). Token bucket
     smooths bursts while still allowing short spikes up to bucket size.

8. **Modular monolith first** — one Spring Boot app, clean packages
   (api / domain / processing / infra). Splitting into microservices
   is documented as future work; for this scale it would add ops cost
   without benefit. (Knowing when NOT to split is an SDE-2 signal.)
   - **Why not microservices from day one?** Each service adds deployment,
     monitoring, network failure modes, and distributed-transaction
     problems. We have one team (us) and one deployable's worth of load.
     Clean package boundaries mean we *can* split the processor out later
     along an existing seam when load or team size demands it.
   - **Why not serverless (Lambda)?** Cold starts hurt the p99 < 200 ms
     API target, long-running Kafka consumers don't fit the Lambda model
     well, and local development/testing gets harder. A containerised
     Spring Boot app is the honest fit for this workload.

## Data Model
- `payments(id, idempotency_key UNIQUE, customer_id, subscription_id,
  amount, currency, status, failure_reason, version, created_at, updated_at)`
- `payment_events(id, payment_id, from_status, to_status, reason, created_at)`
- `outbox(id, aggregate_id, event_type, payload, published_at)`

## Failure Modes We Handle
| Failure | Behaviour |
|---|---|
| Client retries POST | Same idempotency key returns original payment |
| Kafka redelivers event | Claim update affects 0 rows; ignored |
| Gateway timeout | Retry with backoff; status stays PROCESSING |
| Gateway down 10 min | Circuit opens; events queue; no data loss |
| App crashes mid-processing | Event redelivered; claim/idempotency protects |
| Poison event | DLQ after 3 attempts; partition keeps flowing |

## Future Work
- Split processor into its own service; schema registry (Avro).
- Refunds and subscription scheduler.
- Deploy to AWS (ECS Fargate + MSK + RDS) with Terraform.
