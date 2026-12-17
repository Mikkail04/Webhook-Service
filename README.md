# Webhook Delivery Service

![CI](https://github.com/Mikkail04/Webhook-Service/actions/workflows/ci.yml/badge.svg)

A service that accepts events over an HTTP API and reliably delivers them to customer-registered webhook URLs, with **at-least-once** semantics, signed payloads, retries with exponential backoff, and dead-lettering. It keeps working when receivers are slow, down, or flaky, and when workers crash.

Built with Java, Spring Boot, PostgreSQL, and Flyway. Tested against a real Postgres with Testcontainers and load tested with k6.

## How it works

```mermaid
flowchart LR
  Producer[Event producer] -->|POST /events + Idempotency-Key| API
  subgraph App[Spring Boot app]
    API[EventController and EventService]
    Worker[DeliveryWorker]
    Recovery[DeliveryRecovery]
  end
  API -->|one transaction: event + deliveries| DB[(PostgreSQL)]
  Worker -->|claim with FOR UPDATE SKIP LOCKED| DB
  Recovery -->|release stale IN_FLIGHT rows| DB
  Worker -->|signed POST| Receiver[Customer endpoint]
```

1. A customer registers an endpoint (`POST /endpoints`) and receives a signing secret, shown once.
2. A producer sends an event (`POST /events`) with an `Idempotency-Key` header. The service stores the event and one `PENDING` delivery per active endpoint in a single transaction, then returns `202`.
3. Background workers claim due deliveries, sign each body with HMAC-SHA256, and POST it to the endpoint.
4. Every attempt is recorded. Failures are retried with exponential backoff and jitter, and a delivery that runs out of attempts becomes `DEAD`, kept for inspection and manual retry.

```mermaid
stateDiagram-v2
  [*] --> PENDING
  PENDING --> IN_FLIGHT: claimed by a worker
  IN_FLIGHT --> SUCCEEDED: 2xx response
  IN_FLIGHT --> PENDING: failure, retry later with backoff
  IN_FLIGHT --> DEAD: attempts exhausted
  DEAD --> PENDING: manual retry
```

## Run it locally

Requirements: JDK 17 or newer, and Docker.

```bash
docker compose up -d        # PostgreSQL
./mvnw spring-boot:run      # app on http://localhost:8080
```

Configuration comes from environment variables, with local defaults: `DB_URL`, `DB_USER`, `DB_PASSWORD`.

Register an endpoint and send an event:

```bash
curl -X POST localhost:8080/endpoints -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/hook","description":"demo"}'

curl -X POST localhost:8080/events -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-1-created' \
  -d '{"type":"order.created","payload":{"orderId":1}}'
```

Run in Docker:

```bash
docker build -t webhook-service .
docker run --rm -p 8080:8080 -e DB_URL=jdbc:postgresql://host.docker.internal:5432/webhooks webhook-service
```

## API

| Method | Path | Description |
|---|---|---|
| POST | `/endpoints` | Register a webhook URL. The signing secret is returned once. |
| GET | `/endpoints` | List endpoints (never includes secrets). |
| POST | `/events` | Submit an event. Requires an `Idempotency-Key` header. `202` for a new event, `200` for a repeat. |
| GET | `/deliveries?status=DEAD` | Latest 100 deliveries, optionally filtered by status. |
| GET | `/deliveries/{id}/attempts` | Full attempt history: status code, latency, error. |
| POST | `/deliveries/{id}/retry` | Re-queue a `DEAD` delivery. `409` for any other status. |

### What receivers get

```
POST <endpoint url>
Content-Type: application/json
X-Signature: <hex HMAC-SHA256 of the raw body, keyed with the endpoint secret>
X-Delivery-Id: <unique id for this delivery, stable across retries>

{"id": "<event id>", "type": "order.created", "payload": {...}}
```

Receivers verify authenticity by recomputing the HMAC over the exact bytes they received. Because delivery is at-least-once, receivers should use `X-Delivery-Id` to ignore repeats.

## Design decisions and tradeoffs

**PostgreSQL is the queue.** The event and all of its deliveries commit in one transaction, so an event can never exist without its deliveries. No second system can disagree with the database. The tradeoff is that a database queue scales less far than a dedicated broker.

**`FOR UPDATE SKIP LOCKED` for claiming.** Workers claim batches of due rows without blocking each other and without ever taking the same row. A plain `SELECT` followed by an `UPDATE` would let two workers deliver the same message, and unlike the idempotency race there is no unique constraint to catch it. An integration test runs 8 concurrent workers against 200 deliveries and asserts each is claimed exactly once.

**Short transactions, no transaction during the HTTP call.** Claiming and recording results are separate short transactions. Holding a transaction open across a slow request would tie up database connections from a small pool. These two transactions live in a separate class from the worker, because `@Transactional` is ignored on calls within the same class.

**At-least-once delivery.** Over HTTP, a timed-out request may or may not have been processed, so the service retries and relies on `X-Delivery-Id` for receivers to deduplicate. Exactly-once is not achievable here.

**Idempotent event ingestion.** `POST /events` is deduplicated by a `UNIQUE` constraint on the idempotency key, not by a check in Java, which is racy. When two identical requests collide, the loser's transaction fails, and the controller catches that outside the transaction (a failed Postgres transaction is unusable) and returns the winner's event. This was reproduced with parallel requests first: 9 of 10 got `500` before the fix, and all got a clean `200` after.

**Signing the exact bytes sent.** The payload is serialized to JSON once, and that same string is both signed and sent, so the receiver's check cannot fail because of key order or whitespace.

**Crash recovery.** Each claim stamps `locked_at`. A periodic job returns `IN_FLIGHT` rows whose lock is older than five minutes to the queue and counts the lost attempt, so a delivery that keeps crashing workers eventually dies instead of looping forever.

**Backoff with jitter.** The delay doubles per failure (30 seconds base, one hour cap) with randomness, so many failing deliveries do not retry in lockstep.

**Plain UUID foreign keys instead of `@ManyToOne`.** The worker needs exact control over when data loads, with no hidden lazy queries and no lazy-loading failures after a transaction ends. The database still enforces the foreign keys.

**Flyway owns the schema.** Hibernate runs in `validate` mode, so the app refuses to start if the entities drift from the real tables.

## Testing

```bash
./mvnw verify    # 20 tests; the integration tests need Docker
```

- Unit tests cover HMAC signing (against a published test vector), backoff bounds, and delivery state transitions.
- `WebhookSenderTest` runs the HTTP sender against a real local server for success, 5xx, refused connection, and unknown host.
- Integration tests use Testcontainers (real PostgreSQL 16, real migrations):
  - `ClaimConcurrencyTest`: 8 workers race over 200 deliveries, and none is claimed twice.
  - `DeliveryLifecycleTest`: success with a verified signature, retry then success, five failures ending in `DEAD`, stale `IN_FLIGHT` recovery, and a delivery that keeps losing its worker.
- GitHub Actions runs everything on every push and builds the Docker image.

## Performance

Measured on a laptop with PostgreSQL in Docker. k6 ramps `POST /events` from 50 to 200 requests per second over 20 seconds and holds for 40 more, with two active endpoints, so each event produces two deliveries. The script is in `load/post-events.js`.

| | Before | After |
|---|---|---|
| Ingest throughput | 175 events/s average, 0 failures | 175 events/s average, 0 failures |
| Ingest latency | p99 10.5 ms | p99 18.1 ms |
| Deliveries completed during the 60 s test | about 740 | about 10,900 |
| Backlog when the test ended | about 20,000 pending | about 10,000 pending |
| Steady delivery rate | 9.7 per second | about 180 per second |

**Bottleneck found:** the worker claimed one batch of 10 per poll and then slept a second, which capped delivery at about 10 per second even though each delivery takes about 7 ms. **Fix:** keep claiming while batches come back full. Delivery throughput rose roughly 15 times, at the cost of a few milliseconds of ingest latency, since the worker and the API now share the database.

## Known limitations

- **No API authentication.** Anyone who can reach the API can register endpoints and submit events. A real deployment needs per-account API keys, and network access should be restricted until then.
- **No protection against registering internal URLs** (server-side request forgery). Endpoint URLs should be checked against private address ranges.
- **Sending is single-threaded.** Sending several deliveries in parallel is the next throughput step, and the claim logic is already safe for it. Because claiming is safe across processes, running more instances also scales delivery.
- **A reused idempotency key with a different payload** silently returns the original event. Production services store a hash of the request and reject mismatches.
- **Endpoint secrets are stored in plaintext** because the worker needs them on every send. Encrypting them at rest would be the next step.
- **No retention policy** for old events, deliveries, and attempts.
- Not yet deployed to a cloud environment. The Docker image and CI are in place.