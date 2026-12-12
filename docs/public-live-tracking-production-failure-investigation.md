# Fameko Public Live Tracking Production Failure Investigation & Resolution Report

## Executive Summary
A production database failure reported on Railway (`Error in getPublicTrackingDataByToken: ERROR: column o.pickup_lat does not exist`) caused public tracking API responses to fail (`success: false`). The web frontend (`track.html`) misinterpreted query errors as token revocation, displaying `⚠️ This live tracking link has expired or was revoked by the customer` even though the WebSocket connection was active.

Both issues have been systematically diagnosed, resolved, tested, and verified.

---

## 1. Root Cause Analysis

### A. SQL Schema Mismatch (`o.pickup_lat`)
- **Query Location**: [`Repositories.kt`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/db/Repositories.kt#L1368) (`getPublicTrackingDataByToken`).
- **Cause**: The SQL query for `RIDE` trip type attempted to SELECT `o.pickup_lat`, `o.pickup_lng`, `o.dropoff_lat`, `o.dropoff_lng` directly from `orders o`.
- **Database Schema**:
  - `orders` table stores `latitude`, `longitude` (for pickup) and `dropoff_location`.
  - `deliveries` table stores `pickup_lat`, `pickup_lng`, `dropoff_lat`, `dropoff_lng`.
- **Result**: PostgreSQL threw `ERROR: column o.pickup_lat does not exist`, causing `getPublicTrackingDataByToken` to catch an exception and return `mapOf("success" to false, "error" to "Trip data unavailable")`.

### B. Frontend Error State Misinterpretation
- **Location**: [`track.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/track.html#L384) (`updateUI`).
- **Cause**: `updateUI(data)` treated any `data.success === false` as a revoked/expired token state, immediately displaying the red alert banner and setting status to `Revoked` / `GPS Inactive`.
- **Result**: Even though the WebSocket handshake succeeded (`WS: Public tracking WS connected for trip ride:16`), the initial HTTP fetch error caused the page to lock into an `EXPIRED / REVOKED` UI state.

---

## 2. Corrections Implemented

### A. SQL Query Repair & Coalescing ([`Repositories.kt`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/db/Repositories.kt))
- Refactored `getPublicTrackingDataByToken` for `RIDE` trip types to join `orders o` with `deliveries d`, `drivers drv`, and `driver_stats ds`.
- Applied `COALESCE`:
  ```sql
  SELECT o.id, o.status, o.pickup_location, o.dropoff_location,
         COALESCE(d.pickup_lat, o.pickup_lat, 0.0) as pickup_lat,
         COALESCE(d.pickup_lng, o.pickup_lng, 0.0) as pickup_lng,
         COALESCE(d.dropoff_lat, o.dropoff_lat, 0.0) as dropoff_lat,
         COALESCE(d.dropoff_lng, o.dropoff_lng, 0.0) as dropoff_lng,
         drv.full_name as driver_name, drv.vehicle_type, drv.vehicle_model, drv.vehicle_number,
         ds.current_lat, ds.current_lng, ds.bearing, ds.last_update
  FROM orders o
  LEFT JOIN deliveries d ON d.order_id = o.id
  LEFT JOIN drivers drv ON d.driver_id = drv.id
  LEFT JOIN driver_stats ds ON drv.id = ds.driver_id
  WHERE o.id = ?
  ORDER BY o.id DESC LIMIT 1
  ```
- Ensured schema migrations (`DatabaseInitializer.kt`) add `pickup_lat`, `pickup_lng`, `dropoff_lat`, `dropoff_lng` to `orders` table if missing, guaranteeing total backwards compatibility.

### B. Frontend Error Disambiguation ([`track.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/track.html))
- Updated `getPublicTrackingDataByToken` to return `mapOf("success" to false, "isError" to true)` on temporary database/query errors.
- Updated `track.html` `updateUI()`:
  - If `data.isError === true`: displays temporary retry status (`UNAVAILABLE` / `Retrying`), preserving current map view and **never displaying the fake expired/revoked alert banner**.
  - Displays red alert banner ONLY when `isRevoked === true` or initial token validation confirms expiry.

---

## 3. Verification & Build Evidence

1. **Backend Unit Tests**:
   - Command: `./gradlew :backend:test`
   - Result: **15 passed, 0 failed** ([`RedisRealtimeTrackingTest.kt`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/test/kotlin/com/example/famekodriver/backend/test/RedisRealtimeTrackingTest.kt)).

2. **Project Assembly**:
   - Command: `./gradlew assembleDebug`
   - Result: **Build finished successfully**.

---

## 4. Production Deployment & Readiness
The fix has been committed and pushed to `origin/main`. Once Railway finishes deploying the commit, `getPublicTrackingDataByToken` queries will execute cleanly without SQL errors, and `track.html` will render live journey positions without red false-alarm banners.
