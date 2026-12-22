# System Architecture — Tomato Live

## High-Level Overview
Tomato Live is designed as a modular monolith in Java / Spring Boot backed by MySQL for transactional state and Redis for low-latency geospatial indexing, TTL-based presence, distributed locking, and asynchronous dispatch queuing.

```text
[Client / Eval Runner]
        │
        ├── REST (JWT) ──► [Order / Rider / Support Controllers] ──► [MySQL (ACID State)]
        │                                       │
        ├── Webhook ─────► [PaymentWebhookController (HMAC)] ───────┘
        │                                       │
        ├── SSE Stream ──► [TrackingController (SseEmitter)] ◄──┐
        │                                                       │
        └── GPS Pings ───► [RiderController] ──► [Redis GEO + 60s TTL]
                                                        │
                           [Redis Dispatch Queue] ◄─────┘
                                    │
                           [Async DispatchWorker (@Scheduled)]
                                    └──► Redis Lock (SETNX) + 30s Offer Expiry
```

## Data Model (MySQL)
- **`users`**: `id`, `role`, `lat`, `lng`, `max_capacity`, `active_orders_count`
- **`orders`**: `id`, `idempotency_key` (unique), `customer_id`, `restaurant_id`, `rider_id`, `status`, `paid`, `total`, `created_at`, `updated_at`, `version` (optimistic locking)
- **`dispatch_offers`**: `id`, `order_id`, `rider_id`, `status`, `expires_at`
- **`processed_webhooks`**: `event_id` (primary key), `processed_at`

## Key Engineering Trade-Offs
1. **Redis GEO + 60s Key TTL vs. SQL Polling:** Storing rider coordinates in Redis (`GEOADD`) paired with a 60-second expiring key (`rider:online:{id}`) enables sub-millisecond nearest-rider lookups and automatic offline eviction without periodic database cleanup queries.
2. **Async Queue Worker vs. In-Request Dispatch:** Moving an order to `READY` pushes the `orderId` onto a Redis list (`dispatch:queue`), decoupling HTTP response latency from rider matching and retries.
3. **Server-Sent Events (SSE) vs. WebSockets:** Order tracking is primarily server-to-client push; SSE works natively over standard HTTP/1.1 & HTTP/2 with automatic browser reconnection and simpler proxy compatibility.
4. **Distributed Locks + Optimistic Locking:** Redis `SETNX` locks (`lock:dispatch:order:{id}` and `lock:offer:accept:{offerId}`) combined with JPA `@Version` prevent race conditions when multiple riders attempt to accept an offer concurrently.
