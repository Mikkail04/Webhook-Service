# Webhook Delivery Service: Design Doc

## Goal
Accept events over an HTTP API and reliably deliver them to customer-registered
webhook endpoints with **at-least-once** semantics, even when receivers are slow or down.

## Non-goals (v1)
Accounts/auth, Redis rate limiting, UI dashboard, circuit breaker.

## API

| Method | Path | Description |
|---|---|---|
| POST | `/endpoints` | Register a webhook endpoint. Returns its signing secret once. |
| GET | `/endpoints` | List endpoints. |
| POST | `/events` | Submit an event. Requires `Idempotency-Key` header. Returns `202`. |
| GET | `/events/{id}` | Event plus the status of each of its deliveries. |
| GET | `/deliveries?status=DEAD` | List deliveries, filterable by status. |
| GET | `/deliveries/{id}/attempts` | Attempt history (status code, latency, error). |
| POST | `/deliveries/{id}/retry` | Manually re-queue a DEAD delivery. |

### Example
```
POST /events
Idempotency-Key: order-1234-created
{ "type": "order.created", "payload": { "orderId": 1234, "total": 49.99 } }

202 Accepted
{ "id": "…", "type": "order.created", "deliveries": 2 }
```
Sending the same `Idempotency-Key` again returns the original event (`200`), no new deliveries.

## Delivery flow
1. `POST /events` runs in ONE transaction: insert the event, then insert one
   `PENDING` delivery per active endpoint. Return `202`.
2. A worker polls: in a transaction, `SELECT ... WHERE status='PENDING' AND
   next_attempt_at <= now() ORDER BY next_attempt_at LIMIT n FOR UPDATE SKIP LOCKED`,
   marks rows `IN_FLIGHT`, commits.
3. The worker POSTs the payload with headers `X-Signature` (HMAC-SHA256 of the body
   using the endpoint secret) and `X-Delivery-Id`.
4. Record a `delivery_attempts` row. On 2xx -> `SUCCEEDED`. Otherwise increment
   `attempt_count` and set `next_attempt_at = now() + backoff(attempt) + jitter`,
   or `DEAD` once max attempts are reached.
5. Crash recovery: `IN_FLIGHT` rows older than a timeout are returned to `PENDING`.

## Key decisions (fill in as you learn)
- **Why Postgres as the queue?** Transactional with the event insert; no second system.
- **Why SKIP LOCKED?** Workers never block each other or double-claim.
- **Why at-least-once?** Exactly-once is not achievable over HTTP; receivers dedupe
  using `X-Delivery-Id`.
- **At 100x scale?** (answer on Day 8)