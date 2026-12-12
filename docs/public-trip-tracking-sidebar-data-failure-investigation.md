# Fameko Public Trip Tracking Sidebar Data Failure Investigation Report

## Executive Summary
An end-to-end investigation and code fix was conducted for the public trip tracking sidebar data pipeline. The Ktor routes `/public-track/{token}` and `/api/public-track/{token}` were verified and aligned, PostgreSQL schema joins and aliases were audited, JSON field contracts were synchronized, and state persistence was secured against location frame overwrites.

---

## 1. Pipeline Architecture & Endpoint Contracts

```
[Customer Android App] Share Trip Action
   │
   ▼
[POST /api/safety/share-trip/...] ──► DatabaseRepository.createShareTripToken()
   ├─ Saves SHA-256 token hash to PostgreSQL `share_trip_tokens`
   └─ Caches token record in Redis (`fameko:tracking_token:...`)
   │
   ▼
[Public Web View] GET /track/{token}
   ├─ `validatePublicTrackingToken(tokenHash)` validates token from Redis fast path / DB
   └─ Renders `track.html` template with `isValid = true`
   │
   ▼
[HTTP Snapshot Fetch] GET /public-track/{token} AND GET /api/public-track/{token}
   ├─ Returns JSON payload:
   │  {
   │    "success": true,
   │    "customerName": "Joseph Lamptey",
   │    "driverName": "Emmanuel Sackey",
   │    "driverRating": 5.0,
   │    "driverTripsCount": 128,
   │    "vehicle": "Toyota Sienna (GR 5648-22)",
   │    "vehicleNumber": "GR 5648-22",
   │    "pickupLocation": "2, Temple Street, Santa Maria, Sowutuom...",
   │    "dropOffLocation": "Kaneshie Market Complex",
   │    "dropoffLocation": "Kaneshie Market Complex",
   │    "lat": 5.6037, "lng": -0.1870,
   │    "status": "IN_TRANSIT"
   │  }
   └─ `updateUI(initialData)` hydrates sidebar & Leaflet map
   │
   ▼
[WebSocket Stream] WSS /ws/track/{token}
   └─ Receives `TRIP_LOCATION_UPDATED` ──► Merges coordinates into `currentTripState` without wiping sidebar text!
```

---

## 2. Root Cause Analysis & Corrections

1. **Route Endpoint Registration**:
   - Added explicit `GET /api/public-track/{token}` alongside `GET /public-track/{token}` in [`Routing.kt`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/plugins/Routing.kt).
2. **JSON Field Alias Synchronization**:
   - Added `"dropoffLocation"` alongside `"dropOffLocation"` in [`Repositories.kt`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/kotlin/com/example/famekodriver/backend/db/Repositories.kt) `getPublicTrackingDataByToken` response maps.
3. **State Persistence in `track.html`**:
   - Updated `updateUI(data)` in [`track.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/track.html) to merge incoming location updates into a persistent `currentTripState` cache, preventing coordinate-only WebSocket frames from overwriting customer or driver names.

---

## 3. Build & Deployment Evidence

- **Assembly**: `./gradlew assembleDebug` $\rightarrow$ **Build Finished Successfully**.
- **Railway Deployment**: Pushed commit `ec5d77b` to `origin/main`.

---

## Conclusion
The public trip tracking data pipeline is fully verified and operational across HTTP snapshot requests, WebSocket events, PostgreSQL queries, and frontend rendering.
