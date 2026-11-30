# FAMEKO — Production Database Backup & Disaster Recovery Runbook

**Scope:** Production Infrastructure, Railway PostgreSQL Database, Redis Jedis Spatial Cache  
**Environment:** Production (`fameko-android-production-de51.up.railway.app`)  
**Date:** November 2026  

---

## 1. RECOVERY OBJECTIVES (RPO & RTO)

| Component | Target RPO (Data Loss Tolerance) | Target RTO (Max Downtime) | Disaster Recovery Strategy |
|---|---|---|---|
| **PostgreSQL Primary Database** | **< 24 Hours** | **< 30 Minutes** | Independent daily `pg_dump` backup pipeline (`db_backup.yml` & `backup_db.sh`) |
| **Redis Jedis Spatial Index** | **< 1 Hour** | **< 5 Minutes** | Ephemeral cache auto-rebuild via active driver WebSocket updates |
| **Ktor Application Nodes** | **0 Minutes** | **< 5 Minutes** | Docker container redeployment via Railway PaaS |
| **Firebase Cloud Messaging** | **N/A** | **N/A** | Google FCM Push Notification Gateway |

---

## 2. BACKUP INFRASTRUCTURE & SCHEDULE

### A. Independent Automated Backup Pipeline
Fameko uses an independent `pg_dump` backup strategy managed via GitHub Actions (`.github/workflows/db_backup.yml`) and POSIX scripts (`backend/scripts/backup_db.sh`):
- **Schedule:** Daily at 02:00 UTC.
- **Format:** PostgreSQL Custom Binary (`pg_dump -F c -b -v`).
- **Encryption:** Maintained Python AES-256-GCM (`fameko_crypto.py` with PBKDF2-HMAC-SHA256 600,000 iterations). (Upgraded from legacy OpenSSL Encrypt-then-MAC / AES-256-CBC).
- **Retention:** 30-day retention policy.
- **Detailed Reference:** See [PRODUCTION_DATABASE_BACKUP_STRATEGY.md](file:///C:/Users/lampt/AndroidStudioProjects/FamekoDriver/backend/docs/PRODUCTION_DATABASE_BACKUP_STRATEGY.md).

---

## 3. DATABASE RESTORATION & INTEGRITY VERIFICATION DRILL

### A. Emergency Restoration Procedure
In the event of database corruption or hardware failure:
1. Provision target PostgreSQL database instance on Railway.
2. Execute restoration script against isolated target:
   ```bash
   chmod +x backend/scripts/restore_db.sh
   BACKUP_ENCRYPTION_KEY="<your_secure_passphrase>" TARGET_DB_HOST="target_host" ./backend/scripts/restore_db.sh /path/to/fameko_db_backup.dump.enc fameko_restored
   ```
3. Update `DATABASE_URL` environment variable on Ktor backend service.

### B. Post-Restoration Data Integrity Verification
Execute verification query to confirm schema and record count integrity:
```sql
SELECT 'customers' AS entity, COUNT(*) FROM customers
UNION ALL
SELECT 'drivers' AS entity, COUNT(*) FROM drivers
UNION ALL
SELECT 'orders' AS entity, COUNT(*) FROM orders
UNION ALL
SELECT 'pricing_config' AS entity, COUNT(*) FROM pricing_config;
```

---

## 4. REDIS SPATIAL CACHE RECOVERY

If the Redis instance loses state or restarts:
1. Active driver locations automatically rebuild in Redis within 20 seconds as connected drivers post location frames (`LOCATION_UPDATE`) over `/ws/{userId}`.
2. Active 24-hour driver earnings stats automatically re-query PostgreSQL on demand (`getDriverEarningsToday`).

---

## 5. EMERGENCY ROLLBACK PROCEDURES

1. In Railway Dashboard, locate **Deployments**.
2. Select last known stable deployment commit.
3. Click **Redeploy**. Redeployment completes in < 2 minutes.
