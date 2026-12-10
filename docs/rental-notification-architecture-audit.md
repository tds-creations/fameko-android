# FAMEKO — Rental Notification System Architecture Audit & Blueprint

**Date:** June 2026  
**Auditor:** Senior Kotlin/Ktor Backend Architect, PostgreSQL Database Architect & Android QA Lead  
**Scope:** `:backend`, `:core`, `:app` (Driver/Fleet Owner), `:app-customer`

---

## 1. Executive Summary

A comprehensive, evidence-based architectural audit was conducted across Fameko's rental notification infrastructure. 

### Key Audit Highlights:
- **Database Schema**: A basic `notifications` table exists in PostgreSQL (`id`, `user_id`, `user_type`, `title`, `message`, `type`, `is_read`, `created_at`). However, **no repository methods or API routes exist to write to or query this table**.
- **Fleet Owner Inbox**: `FleetNotificationsScreen.kt` currently renders **8 hardcoded mock notification samples**. It has no connection to backend API endpoints or live WebSocket event streams.
- **Customer Notification Center**: Notifications in `CustomerMapViewModel` are stored **in-memory only**. They are lost completely whenever the app process restarts.
- **Delivery Pipelines**: Real-time WebSocket delivery (`sendToUser()`) and FCM push fallback (`PushNotificationHelper`) are active, but operate without persistent outbox retries or deduplication IDs.
- **Deep-Linking & Direct Navigation**: FCM intents in `FamekoMessagingService` launch `DriverSplashActivity` or `CustomerSplashActivity` without navigation metadata (`target_screen`, `rental_id`). Tapping notifications opens the splash screen instead of target rental detail screens.

---

## 2. Existing System Architecture

```
[Rental Event Trigger]
       │
       ├──► [Backend API Handler (Routing.kt)]
       │         │
       │         └──► [notifyRentalStatusUpdate() (RentalScheduler.kt)]
       │                   │
       │                   ├──► [sendToUser() (Sockets.kt)]
       │                   │         │
       │                   │         ├── (Connected) ──► WS Frame to Client
       │                   │         │
       │                   │         └── (Offline)   ──► [PushNotificationHelper] ──► FCM Gateway
       │                   │                                                           │
       │                   │                                                           └──► [FamekoMessagingService]
       │                   │                                                                      │
       │                   │                                                                      └──► System Notification Bar
       │                   │
       │                   └──► [Missing: Persistent PostgreSQL Insert & Outbox Record]
       │
       └──► [Missing: Notification History API Endpoints]
```

---

## 3. PostgreSQL Notification Schema Assessment

### Existing Table Definition (`DatabaseInitializer.kt:288-297`):
```sql
CREATE TABLE IF NOT EXISTS notifications (
    id SERIAL PRIMARY KEY,
    user_id INTEGER NOT NULL,
    user_type TEXT NOT NULL,
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    type TEXT NOT NULL,
    is_read BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
```

### Audit Evaluation Table:

| Field | Status in Production | Recommended Schema Addition |
| :--- | :--- | :--- |
| `id` | **IMPLEMENTED** (`SERIAL PRIMARY KEY`) | Maintain existing `SERIAL` primary key. |
| `user_id` | **IMPLEMENTED** (`INTEGER NOT NULL`) | Maps to `drivers.id` or `customers.id`. |
| `user_type` | **IMPLEMENTED** (`TEXT NOT NULL`) | Values: `'driver'`, `'customer'`, `'fleet'`, `'admin'`. |
| `title` | **IMPLEMENTED** (`TEXT NOT NULL`) | Notification title header. |
| `message` | **IMPLEMENTED** (`TEXT NOT NULL`) | Notification body content. |
| `type` | **IMPLEMENTED** (`TEXT NOT NULL`) | Category/event type (e.g., `RENTAL_UPDATE`, `BOOKING_REQUEST`). |
| `is_read` | **IMPLEMENTED** (`BOOLEAN DEFAULT FALSE`) | Maintain unread flag. |
| `created_at` | **IMPLEMENTED** (`TIMESTAMP DEFAULT CURRENT_TIMESTAMP`) | Event creation timestamp. |
| `rental_id` | **MISSING** | `INTEGER REFERENCES rentals(id) ON DELETE SET NULL` |
| `booking_code` | **MISSING** | `TEXT` |
| `vehicle_id` | **MISSING** | `INTEGER REFERENCES rental_vehicles(id) ON DELETE SET NULL` |
| `target_screen` | **MISSING** | `TEXT` |
| `action_payload` | **MISSING** | `TEXT` (JSON structured data) |
| `read_at` | **MISSING** | `TIMESTAMP` |

---

## 4. Migration Framework Assessment

- **Primary Schema Manager**: `DatabaseInitializer.kt` executes HikariCP database initialization and runs idempotent `ALTER TABLE ... ADD COLUMN IF NOT EXISTS ...` migration statements on startup.
- **Migration Policy**: Schema extensions will be applied in `DatabaseInitializer.kt` using idempotent statements alongside a versioned migration file `V3__extend_notifications_and_outbox.sql` for deployment pipelines. All existing notification data will survive without data loss.

---

## 5. Backend Notification Persistence Assessment

- **Current State**: **DEFECTIVE / INCOMPLETE**.
- `Repositories.kt` contains zero methods to write to or read from the `notifications` table.
- **Required Persistence Addition**:
  - `createPersistentNotificationWithOutbox(...)`: Inserts a persistent notification and matching `notification_outbox` record atomically inside rental state transition database connections.
  - `getUserNotifications(...)`: Retrieves paginated notification records.
  - `markNotificationAsRead(...)`: Updates `is_read = TRUE` and `read_at = CURRENT_TIMESTAMP` atomically.

---

## 6. JWT Authentication and Recipient Isolation

- **Current State**: **PARTIALLY IMPLEMENTED**.
- Ktor `JwtConfig` and session management validate JWT tokens for API routes.
- **Gap**: Since no notification REST endpoints currently exist, recipient authorization must be enforced at the endpoint level (`GET /notifications`, `POST /notifications/{id}/read`, `DELETE /notifications/{id}`), deriving recipient user ID and role strictly from the verified JWT principal.

---

## 7. WebSocket Delivery Assessment

- **Current State**: **IMPLEMENTED**.
- `sendToUser(userId, type, payload)` in `Sockets.kt:283` handles real-time WebSocket frames to connected clients or publishes across Redis cluster nodes (`RedisManager.publishWsEvent`).
- **Gaps**: `sendToUser` does not currently include `notification_id` or structured navigation targets (`target_screen`, `rental_id`, `booking_code`).

---

## 8. FCM Delivery Assessment

- **Current State**: **IMPLEMENTED**.
- `PushNotificationHelper.sendNotification(token, title, body, data)` in `Firebase.kt:33` formats and dispatches messages to FCM tokens.
- **Gaps**: Data payload only carries basic `title` and `message`. Navigation extras (`target_screen`, `rental_id`, `booking_code`) are missing.

---

## 9. Rental Lifecycle Event Coverage Matrix

| Rental Event | Handler Location | Current WS | Current FCM | DB Persistent | Required Target Screen |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `PENDING_OWNER_APPROVAL` | `Routing.kt:1588` | **YES** | **YES** | **MISSING** | `REVIEW_RENTAL_REQUEST` |
| `APPROVED_AWAITING_PAYMENT` | `Routing.kt:1622` | **YES** | **YES** | **MISSING** | `CUSTOMER_RENTAL_DETAILS` |
| `REJECTED` | `Routing.kt:1634` | **YES** | **YES** | **MISSING** | `CUSTOMER_RENTAL_DETAILS` |
| `BOOKED` | `Routing.kt:1647` | **YES** | **YES** | **MISSING** | `FLEET_ACTIVE_RENTAL` |
| `HANDOVER` / `ACTIVE` | `Routing.kt:1950` | **YES** | **YES** | **MISSING** | `CUSTOMER_ACTIVE_RENTAL` |
| `RETURN_PENDING` | `Routing.kt:1659` | **YES** | **YES** | **MISSING** | `FLEET_RETURN_INSPECTION` |
| `RETURN_INSPECTION` / `COMPLETED` | `Routing.kt:1672` | **YES** | **YES** | **MISSING** | `FLEET_RENTAL_DETAILS` |
| `RENTAL_OVERDUE` | `RentalScheduler.kt:50` | **YES** | **YES** | **MISSING** | `CUSTOMER_ACTIVE_RENTAL` |
| `EXPIRED` | `RentalScheduler.kt:43` | **YES** | **YES** | **MISSING** | `CUSTOMER_RENTAL_DETAILS` |
| `CANCELLED` | `Routing.kt:1689` | **YES** | **YES** | **MISSING** | `CUSTOMER_RENTAL_DETAILS` |

---

## 10. Transactional Outbox Feasibility Assessment

- **Current State**: **MISSING**.
- **Feasibility**: High. Introducing `notification_outbox` table and an outbox worker loop in `RentalScheduler.kt` allows background retries for failed WebSocket/FCM delivery without blocking active database transactions during network calls.

```sql
CREATE TABLE IF NOT EXISTS notification_outbox (
    id SERIAL PRIMARY KEY,
    notification_id INTEGER REFERENCES notifications(id) ON DELETE CASCADE,
    event_type TEXT NOT NULL,
    recipient_user_id INTEGER NOT NULL,
    recipient_role TEXT NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    attempt_count INTEGER DEFAULT 0,
    last_attempt_at TIMESTAMP,
    next_retry_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status TEXT DEFAULT 'PENDING',
    last_error TEXT,
    delivered_ws_at TIMESTAMP,
    delivered_fcm_at TIMESTAMP
);
```

---

## 11. Core Network and Repository Architecture Audit

- **`GeocodingService.kt`**: Contains Retrofit endpoints for Auth, Driver, Orders, and Rentals (`@POST("rentals/book")`, `@GET("driver/rentals/{driverId}")`).
- **Retrofit Extension**: Notification REST endpoints (`@GET("notifications")`, `@POST("notifications/{id}/read")`, etc.) will be added directly to `GeocodingService.kt`.
- **`RentalRepository.kt`**: Wraps network calls and will include Kotlin methods for querying and updating notifications.

---

## 12. Fleet Owner Notification Inbox Assessment

- **File**: `FleetNotificationsScreen.kt` (`:app`)
- **Status**: **DEFECTIVE (Mock Data Only)**.
- **Findings**: Lines 35-95 use a hardcoded `remember { listOf(...) }` with sample notifications (`"Kwame Boateng requested 2023 Toyota RAV4 XLE..."`).
- **Required Action**: Remove sample list, inject `RentalRepository`, fetch backend notifications, listen to real-time WebSocket updates, implement mark as read/delete, and add tap navigation.

---

## 13. Customer Notification Centre Assessment

- **File**: `CustomerSupportScreens.kt` (`NotificationsScreen`) (`:app-customer`)
- **Status**: **PARTIALLY IMPLEMENTED**.
- **Findings**: Observes `CustomerMapViewModel.notifications` in memory. Does not query persistent notification history from backend upon launch.
- **Required Action**: Integrate REST API endpoint to load notification history from PostgreSQL upon startup.

---

## 14. Deep-Link and Navigation Architecture Audit

- **Driver Splash Activity** (`DriverSplashActivity.kt`): Ignores launch intent extras.
- **Customer Splash Activity** (`CustomerSplashActivity.kt`): Ignores launch intent extras.
- **Messaging Services**: `FamekoMessagingService.kt` in both apps builds launch intents pointing to SplashActivity without appending `target_screen`, `rental_id`, or `booking_code`.
- **Target Route Mapping**:
  - Fleet Owner: `REVIEW_RENTAL_REQUEST`, `FLEET_RENTAL_DETAILS`, `FLEET_ACTIVE_RENTAL`, `FLEET_RETURN_INSPECTION`, `FLEET_VEHICLE_DETAILS`, `FLEET_RENTAL_REQUESTS`
  - Customer: `CUSTOMER_RENTAL_DETAILS`, `CUSTOMER_ACTIVE_RENTAL`, `CUSTOMER_RENTAL_CATALOGUE`

---

## 15. Existing Functionality That Must Be Preserved

- Everyday Customer Discount & Rental Rates calculation engine in `Routing.kt`.
- Cash payment confirmation flow for rentals (`recordCashPayment`).
- Physical vehicle return inspection flow (`requestRentalReturn` & `confirmVehicleReturn`).
- Custom high-priority notification channel `fameko_new_order_requests_v2` with audio sonification.
- Multi-node WebSocket cluster pub/sub using Redis (`RedisManager.publishWsEvent`).

---

## 16. Identified Defects and Missing Features

1. **Defect 1**: Fleet Owner notification inbox uses hardcoded mock notifications.
2. **Defect 2**: Notifications are not saved to the PostgreSQL `notifications` table.
3. **Defect 3**: Customer app notifications disappear on process restart.
4. **Defect 4**: Notification taps open Splash screen without deep-linking to target rental screens.
5. **Defect 5**: Unreliable push delivery without persistent outbox retries.

---

## 17. Security and Data-Integrity Risks

- **Account Isolation**: Ensure notification queries filter strictly by JWT authenticated user ID and role to prevent cross-account data leaks.
- **Unverified Deep-Links**: Validate rental ownership on backend before opening target screens from notification taps.

---

## 18. Exact File Modification Plan

| File | Module | Proposed Modifications |
| :--- | :--- | :--- |
| `DatabaseInitializer.kt` | `:backend` | Extend `notifications` table, create `notification_outbox`, add indexes. |
| `Repositories.kt` | `:backend` | Add notification CRUD operations & atomic outbox insertion. |
| `Routing.kt` | `:backend` | Add `/notifications` REST routes; trigger notification creation in lifecycle routes. |
| `Sockets.kt` | `:backend` | Refactor `sendToUser` to include notification routing metadata. |
| `RentalScheduler.kt` | `:backend` | Add outbox retry worker loop; trigger notifications for overdue/expired rentals. |
| `GeocodingService.kt` | `:core` | Add Retrofit endpoint definitions for `/notifications`. |
| `RentalRepository.kt` | `:core` | Add client repository methods for notification operations. |
| `NotificationHelper.kt` | `:core` | Format pending intents with routing extras (`target_screen`, `rental_id`). |
| `FamekoMessagingService.kt` | `:app` | Extract metadata from FCM data map and populate `NotificationHelper`. |
| `DriverSplashActivity.kt` | `:app` | Forward notification launch extras to `FleetManagementScreen`. |
| `FleetManagementScreen.kt` | `:app` | Parse deep links and navigate directly to target rental screens. |
| `FleetNotificationsScreen.kt` | `:app` | Replace sample data with `RentalRepository` API & WebSocket stream. |
| `FamekoMessagingService.kt` | `:app-customer` | Extract FCM metadata for customer notifications. |
| `CustomerSplashActivity.kt` | `:app-customer` | Forward notification launch extras to `CustomerMapActivity`. |
| `CustomerMapActivity.kt` | `:app-customer` | Handle deep-link navigation to customer rental screens. |
| `CustomerSupportScreens.kt` | `:app-customer` | Connect `NotificationsScreen` to backend notification API. |

---

## 19. Ordered Implementation Phases

- **Phase 2**: Database Schema, Outbox & Persistence Layer
- **Phase 3**: Secure REST API & Core Network DTOs
- **Phase 4**: Event Dispatch & Outbox Worker Integration
- **Phase 5**: Controlled Deep-Link Contract & Direct Navigation
- **Phase 6**: Fleet Owner Notification Inbox Integration
- **Phase 7**: Customer Notification Center Integration
- **Phase 8**: Preference Enforcement
- **Phase 9**: Automated Test Suite Development
- **Phase 10**: Production Verification & Gate Checks

---

## 20. Automated and Physical Testing Plan

- **Backend Integration Tests**: `RentalNotificationSystemTest.kt` covering schema, persistence, outbox retries, 12 lifecycle triggers, pagination, read-state consistency (`is_read` & `read_at`), and JWT isolation.
- **Android UI & Navigation Tests**: Testing cold start, backgrounded launch, warm resume, backstack state, and real-time WebSocket inbox merging.
- **Physical Device Tests**: End-to-end rental lifecycle verification across two connected Android devices.

---

## 21. Production Risks and Dependencies

- Database migrations must execute idempotently using `ALTER TABLE ... ADD COLUMN IF NOT EXISTS ...`.
- WebSocket session cleanup must be handled gracefully during network reconnects.

---

## 22. Final Recommendations

1. Approve Task 1 Architecture Audit Report.
2. Proceed to Task 2 (Database Schema & Persistence Layer) upon authorization.
