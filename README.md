# Tomato Live — Real-Time Food Delivery Dispatch & Tracking API

A Spring Boot backend service for real-time order management, geospatial rider tracking, asynchronous dispatch queuing, HMAC-verified payment webhooks, SSE live tracking, and grounded AI support.

## Tech Stack
- **Backend:** Java 17+, Spring Boot 3.4.5, Spring Security (JWT), Spring Data JPA, Spring Data Redis
- **Database & Cache:** MySQL 8.0 + Redis (Memurai)
- **API Docs:** OpenAPI / Swagger UI at `/docs`

## Setup & Run Locally
1. Ensure **MySQL** and **Redis** are running locally.
2. Copy `.env.example` to `.env` (or configure `src/main/resources/application.properties`).
3. Build and run:
   ```bash
   mvn spring-boot:run
   ```
4. Open Swagger UI at `http://localhost:8080/docs`.

## Feature Checklist
- [x] **M1:** JWT Role-Based Auth (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`) & Unified Error Envelope
- [x] **M2:** Order State Machine (`PLACED -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED`) & `Idempotency-Key`
- [x] **M3:** Rider Location Ingestion (`POST /api/riders/:id/location`) with Redis GEO & 60s Offline TTL
- [x] **M4:** Async Dispatch Queue Worker, 30s Offer Timeout & Redis Distributed Locks
- [x] **M5:** Realtime Tracking via Server-Sent Events (`GET /api/orders/:id/track`)
- [x] **M6:** HMAC-SHA256 Signed Payment Webhook (`POST /api/payments/webhook`) with Idempotent Event Log
- [x] **M7:** Grounded Support Endpoint (`POST /api/support/ask`) with Delay Classification
- [x] **Eval Hook:** `POST /api/eval/actors` toggled via `EVAL_ENABLED`

## Live Tracking (SSE)
Connect to `GET /api/orders/{id}/track` (`Accept: text/event-stream`). The server emits `connected` initially and pushes `update` events containing `order_id`, `status`, `rider_lat`, `rider_lng`, and `eta_minutes` whenever a rider accepts an offer or pings a new GPS location.

## Sample Test Actors
Call `POST /api/eval/actors` with:
```json
{
  "riders": 2,
  "restaurants": 1,
  "customers": 1,
  "near": { "lat": 12.9716, "lng": 77.5946 },
  "rider_capacity": 2
}
```
This seeds test users in MySQL/Redis and returns their IDs and Bearer JWT tokens.

## AI Usage Log
- Used AI assistance to scaffold the Spring Boot 3 Maven configuration, structure modular packages (`auth`, `order`, `payment`, `rider`, `dispatch`, `tracking`, `support`, `eval`), and verify HMAC-SHA256 signature validation and Redis distributed lock patterns.
- All code was reviewed, integrated, and tested locally against MySQL 8 and Redis.
