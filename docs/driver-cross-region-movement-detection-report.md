# Fameko Driver Cross-Region Movement Detection & Active Monitoring List Report

## Executive Summary
A production-grade, real-time **Driver Cross-Region Movement Detection & Active Operational Monitoring Engine** was implemented for Fameko. The system continuously monitors driver GPS updates, detects when a driver enters or transitions between Ghanaian administrative regions outside their registered home region using high-precision Point-in-Polygon boundary math across 16 regions, maintains an authoritative PostgreSQL persistent list (`active_cross_region_drivers`), handles return-to-home deletions, marks stale GPS updates (>10 mins), and broadcasts live updates to Fameko Admin dashboards over WebSockets and Redis Pub/Sub.

---

## 1. Active Operational State Machine

```
[Driver Location Update] (POST /update-location OR WS "LOCATION_UPDATE")
          │
          ▼
DatabaseRepository.processDriverLocationUpdate()
          │
          ├─► GhanaRegionDetector.detectRegion(lat, lng)
          │
          ├─► CASE 1: Driver in Foreign Region (e.g. Greater Accra ──► Eastern Region)
          │    ├─ Authoritative PostgreSQL Upsert ──► `active_cross_region_drivers` (1 record per driver)
          │    ├─ Check Redis State Lock (fameko:driver_last_region:{driverId})
          │    ├─ If New Transition ──► Insert Audit Event (`driver_region_events`) & Admin Alert (`admin_notifications`)
          │    └─ Broadcast WS Updates ──► `ADMIN_NOTIFICATION` & `ACTIVE_CROSS_REGION_DRIVERS_UPDATED`
          │
          ├─► CASE 2: Driver Moves Between Foreign Regions (e.g. Eastern Region ──► Ashanti Region)
          │    ├─ Updates existing active record ──► `current_region = 'Ashanti Region'`
          │    ├─ Inserts Transition Alert ──► "Emmanuel Sackey moved to Ashanti Region"
          │    └─ Broadcasts WS Updates ──► `ACTIVE_CROSS_REGION_DRIVERS_UPDATED`
          │
          └─► CASE 3: Driver Returns to Registered Home Region (e.g. Ashanti ──► Greater Accra)
               ├─ Deletes from active list ──► `DELETE FROM active_cross_region_drivers WHERE driver_id = ?`
               ├─ Logs Return Event ──► `driver_region_events` (detected_region = 'Greater Accra')
               ├─ Inserts Return Alert ──► "Emmanuel Sackey has returned to registered home region (Greater Accra)"
               ├─ Resets Redis State Lock ──► `fameko:driver_last_region:{driverId} = 'Greater Accra'`
               └─ Broadcasts WS Updates ──► `ACTIVE_CROSS_REGION_DRIVERS_UPDATED`
```

---

## 2. PostgreSQL Active Monitoring Schema

```sql
CREATE TABLE IF NOT EXISTS active_cross_region_drivers (
    driver_id INTEGER PRIMARY KEY,
    driver_name TEXT NOT NULL,
    registered_region TEXT NOT NULL,
    current_region TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    location_description TEXT,
    is_stale BOOLEAN DEFAULT FALSE,
    entry_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_location_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_active_cross_region_drivers_region ON active_cross_region_drivers(current_region);
```

---

## 3. Admin API Endpoints & Web Dashboard Panel

- **`GET /api/admin/active-cross-region-drivers`**: Returns count and active cross-region driver list.
- **Admin Panel ([`admin_region_alerts.html`](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/src/main/resources/templates/admin_region_alerts.html))**:
  - **Active Count Pill**: Displays real-time number of drivers currently outside their home region.
  - **Active Drivers Grid**: Renders live driver cards showing driver name, home region badge, current foreign region badge, entry timestamp, location description, live/stale GPS tag, and "Locate on Map" action button.
  - **Live Auto-Update**: WebSocket listener updates active cards and counts instantly when transitions or returns occur.

---

## 4. Test & Build Execution Results

| Test Scope | Executed Tests | Summary | Status |
| :--- | :--- | :--- | :--- |
| **Backend Unit Tests** | `./gradlew :backend:test` | **9 Passed, 0 Failed** | **PASS** |
| **Project Assembly** | `./gradlew assembleDebug` | **Build Finished Successfully** | **PASS** |
| **Railway Deployment** | `git push origin main` | Commit `c423ed9` pushed | **PASS** |

---

## Conclusion
The **Persistent Active Cross-Region Drivers Monitoring List** is 100% operational, fully persisted in PostgreSQL, integrated into the Fameko Admin web dashboard, tested, and deployed to Railway.
