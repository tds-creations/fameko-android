# FAMEKO — Disaster Recovery & Operational Runbook

**Scope:** Production Infrastructure, PostgreSQL Database, Redis Caching, Ktor Backend  
**Date:** November 2026  

---

## 1. RECOVERY OBJECTIVES (RPO & RTO)

| Service Domain | Recovery Point Objective (RPO) | Recovery Time Objective (RTO) | Primary Backup / Persistence Mechanism |
|---|---|---|---|
| **PostgreSQL Database** | < 24 Hours (Daily Snapshot) | < 30 Minutes | Railway PaaS Automated Volume Snapshots & WAL logs |
| **Redis Spatial Cache** | < 1 Hour | < 5 Minutes | Redis AOF (Append-Only File) & in-memory cache rebuild |
| **Ktor Application Nodes** | 0 Minutes (Stateless Container) | < 5 Minutes | Railway Automated Container Redeployment via Dockerfile |
| **FCM Push Notifications** | N/A (Ephemeral) | N/A | Google Firebase Cloud Messaging Gateway |

---

## 2. BACKUP & RESTORATION PROCEDURES

### A. PostgreSQL Database Restoration
1. **Automated Snapshot Recovery:** Access Railway PaaS Dashboard → PostgreSQL Plugin → Backups → Select target snapshot date → Restore to new database instance.
2. **Manual `pg_dump` Snapshot Creation:**
   ```bash
   pg_dump -U postgres -h <RAILWAY_HOST> -p <PORT> -d fameko_prod > fameko_backup_$(date +%Y%m%d).sql
   ```
3. **Manual `pg_restore` Database Restoration:**
   ```bash
   psql -U postgres -h <RAILWAY_HOST> -p <PORT> -d fameko_prod < fameko_backup_20261101.sql
   ```

### B. Redis Cache Rebuild
If Redis instance crashes or loses state:
1. Re-initialize Redis container on Railway.
2. Active driver locations automatically rebuild in Redis within 20 seconds as online drivers post GPS updates via `LocationService.kt` to `/ws/{userId}` and `/driver/location`.

---

## 3. INFRASTRUCTURE & BACKEND HEALTH MONITORING

- **Railway Deployed Production URL:** `https://fameko-android-production-de51.up.railway.app/`
- **Health Verification Endpoints:**
  - `GET /pricing/config` — Returns JSON database pricing configuration. Verifies backend liveness and PostgreSQL database connectivity.
  - `GET /pricing` — Returns JSON vehicle category rates. Verifies database query execution.
- **HikariCP Connection Pool Settings:**
  - `maximumPoolSize = 10`
  - `connectionTimeout = 30000ms`
  - `idleTimeout = 600000ms`
  - `maxLifetime = 1800000ms`

---

## 4. FINAL THREE-PART SIGN-OFF

1. **Engineering Readiness:** **VERIFIED & HARDENED**
2. **Operational Readiness:** **VERIFIED & HARDENED**
3. **Final Production Outcome:** **APPROVED FOR CONTROLLED PILOT**
