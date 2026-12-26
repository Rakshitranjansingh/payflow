# PayFlow — Requirements Document

## 1. Problem Statement
Subscription businesses (like Alexa subscriptions) charge customers on a
recurring basis. Payment requests arrive in bursts, downstream bank/gateway
calls are slow and unreliable, and a customer must never be charged twice
for the same subscription cycle. PayFlow is a backend service that accepts
payment requests, processes them asynchronously and safely, and reports
status — even when parts of the system fail.

## 2. Users / Actors
- **Client system** (e.g. subscription service): creates payment requests,
  queries status. Authenticates with an API key.
- **Payment gateway** (simulated): actually moves money; can be slow,
  can time out, can fail.
- **Operator**: monitors failures, replays dead-letter events.

## 3. Functional Requirements
- FR1: Create a payment with amount, currency, customer id, subscription id,
  and a client-supplied **idempotency key**. Same key + same payload returns
  the original payment; same key + different payload is rejected (409).
- FR2: Payment lifecycle: CREATED → PROCESSING → SUCCEEDED / FAILED.
  Every transition is recorded with timestamp and reason.
- FR3: Processing is asynchronous via Kafka. API responds 202 Accepted
  immediately after durable save.
- FR4: Failed gateway calls are retried with exponential backoff
  (max 3 attempts), then moved to a Dead Letter Queue (DLQ) topic.
- FR5: Query payment status by id; list payments by customer.
- FR6: Webhook-style status events are published to a `payment-events`
  Kafka topic for downstream consumers (notifications, invoicing).
- FR7: Per-customer rate limiting on payment creation.

## 4. Non-Functional Requirements
- NFR1: **Exactly-once effect**: a payment is charged at most once,
  even if the API request, Kafka event, or consumer processing repeats.
- NFR2: **Availability**: API stays up when the gateway is down;
  requests queue in Kafka instead of failing.
- NFR3: **Latency**: create-payment API p99 < 200 ms (no gateway call
  in the request path).
- NFR4: **Throughput target**: sustain 500 payments/sec in load test
  on a laptop-class Docker setup; measure and publish real numbers.
- NFR5: **Observability**: structured logs with payment id correlation,
  health endpoint, basic metrics (processed, failed, DLQ count).
- NFR6: **Security**: API key auth, input validation, no card data stored.

## 5. Out of Scope (v1)
- Real money movement / real gateway integration (simulated gateway).
- Refunds, partial payments, multi-currency conversion.
- User-facing UI (API + README only).
- Multi-region deployment.

## 6. Success Criteria
- Duplicate requests/events never double-charge (proven by tests).
- Gateway outage does not lose payments (proven by failure test).
- Load test numbers documented in README.
- A new developer can run everything with one `docker compose up`.
