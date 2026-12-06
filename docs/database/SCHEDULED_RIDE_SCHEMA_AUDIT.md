# FAMEKO — SCHEDULED RIDE SERVICE DATABASE SCHEMA AUDIT

## 1. Service Scope
The Scheduled Ride Service allows customers to reserve rides hours or days in advance. Background workers process scheduled pickups, notify available drivers, and convert reservations into active dispatches.

---

## 2. Table & Column Dependency Audit

### 2.1 `orders.scheduled_time`
- `scheduled_time`: `TIMESTAMP` — Future pickup timestamp.
- When `scheduled_time` is present and non-null, the order is treated as a Scheduled Ride reservation rather than an immediate dispatch.
- Evaluated by `OrderScheduler` background worker running every 60 seconds in `backend/src/main/kotlin/com/example/famekodriver/backend/plugins/OrderScheduler.kt`.

### 2.2 `deliveries` Linkage
- When a scheduled ride time arrives (`scheduled_time <= CURRENT_TIMESTAMP + 15 minutes`), `OrderScheduler` creates an active `deliveries` record and broadcasts `NEW_DELIVERY` WebSocket events to nearby online drivers.

---

## 3. Operational Integrity Verification
- `orders.scheduled_time` is the single source of truth distinguishing advance ride bookings from immediate ride Hailings.
- **Verdict**: `orders.scheduled_time` is **CATEGORY A (ESSENTIAL)**. It must never be dropped or converted to text.
