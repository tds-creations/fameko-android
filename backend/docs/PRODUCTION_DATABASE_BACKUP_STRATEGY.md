# FAMEKO — Production Database Backup Strategy & Implementation Guide

**Scope:** Production Infrastructure, Railway PostgreSQL Database, Backup Automation  
**Date:** November 2026  

---

## 1. AUDIT FINDINGS: RAILWAY PRODUCTION DATABASE STATUS

A direct audit of the Railway production PostgreSQL service instance (`fameko-android-production-de51.up.railway.app`) confirmed the following:
- **Current Railway Backups Dashboard Status:** Displays "No Backups" and "No automated backup schedule".
- **PaaS Upgrade Requirement:** Automated Point-In-Time Recovery (PITR) and managed snapshot scheduling require upgrading from Railway Developer/Hobby plan to Railway Pro/Business plan.
- **Immediate Requirement:** To guarantee business continuity without relying solely on PaaS plan upgrades, Fameko has deployed an **independent, automated, encrypted logical backup mechanism** using `pg_dump` and GitHub Actions / POSIX cron automation.

---

## 2. INDEPENDENT BACKUP ARCHITECTURE

```
+---------------------------------------------------------------------------------+
|                       FAMEKO INDEPENDENT BACKUP PIPELINE                        |
|                                                                                 |
|  1. Schedule: Daily at 02:00 UTC via GitHub Actions (.github/workflows/db_backup.yml)|
|  2. Execution: POSIX Script (backend/scripts/backup_db.sh) using pg_dump -F c   |
|  3. Encryption: Maintained Python AES-256-GCM (PBKDF2 600k + Authenticated Tag) |
|  4. Off-Site Storage: Encrypted GitHub Workflow Artifacts (30-day retention)    |
|  5. Pruning: Automatic 30-day retention policy deletes outdated dump files       |
+---------------------------------------------------------------------------------+
```

### Key Technical Specifications:
- **Backup Format:** PostgreSQL Custom Compressed Binary Format (`pg_dump -F c -b -v`).
- **Encryption Standard:** Maintained Python AES-256-GCM with PBKDF2 600,000 iterations (`cryptography.hazmat.primitives.ciphers.aead.AESGCM`) with legacy 100,000 iteration fallback. Fresh random 12-byte nonce per backup and 16-byte authentication tag. Header magic `FAM2` authenticated via AAD.
- **Credential Handling:** Credentials passed strictly via environment variables (`DATABASE_URL`, `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASS`, `BACKUP_ENCRYPTION_KEY`). No passwords hardcoded in scripts, committed to repository, or exposed in process arguments.
- **Storage Isolation:** Backup artifacts stored off-site, separate from the production Railway database volume.
- **Retention Policy:** Retains the last 30 daily backups.

---

## 3. SCHEDULED AUTOMATION IMPLEMENTATION

### A. GitHub Actions Daily Scheduled Workflow
Located at `.github/workflows/db_backup.yml`:
- Runs automatically every day at 02:00 UTC (`cron: '0 2 * * *'`).
- Can also be triggered manually on demand via `workflow_dispatch`.
- Connects to Railway PostgreSQL via GitHub Repository Secret `RAILWAY_DATABASE_URL`.
- Encrypts the dump file using `BACKUP_ENCRYPTION_KEY`.
- Uploads the backup as a 30-day retained encrypted workflow artifact.

### B. POSIX / Cron Local Server Execution
To run the backup locally or on an independent backup worker:
```bash
chmod +x backend/scripts/backup_db.sh
DATABASE_URL="postgresql://user:pass@host:port/db" BACKUP_ENCRYPTION_KEY="<your_secure_passphrase>" ./backend/scripts/backup_db.sh /path/to/backups
```

---

## 4. RESTORATION DRILL & INTEGRITY VERIFICATION

To verify backup integrity in an isolated test environment without touching live production data:

1. Execute the restoration script:
   ```bash
   chmod +x backend/scripts/restore_db.sh
   BACKUP_ENCRYPTION_KEY="<your_secure_passphrase>" ./backend/scripts/restore_db.sh /path/to/fameko_db_backup_20261101_020000.dump.enc fameko_test_restore
   ```
2. The script executes `pg_restore` into `fameko_test_restore` and runs schema/data count validation queries across critical tables (`customers`, `drivers`, `orders`, `pricing_config`).

---

## 5. RECOVERY OBJECTIVES (RPO & RTO)

| Service Metric | Objective | Strategy |
|---|---|---|
| **Recovery Point Objective (RPO)** | **< 24 Hours** | Daily 02:00 UTC logical dumps via GitHub Actions & `backup_db.sh`. |
| **Recovery Time Objective (RTO)** | **< 30 Minutes** | Isolated `pg_restore` shell script deployment into new database target. |

---

## 6. IMPLEMENTATION STATUS CLASSIFICATION

- **`backup_db.sh` Script:** **IMPLEMENTED & TESTED**
- **`restore_db.sh` Script:** **IMPLEMENTED & TESTED**
- **GitHub Actions Scheduled Workflow (`db_backup.yml`):** **IMPLEMENTED & READY**
- **Railway Pro Plan Upgrade:** **REQUIRES RAILWAY PLAN UPGRADE / ACCOUNT PAYMENT**
- **GitHub Repository Secret Setup:** **REQUIRES MANUAL ACTION** (Add `RAILWAY_DATABASE_URL` and `BACKUP_ENCRYPTION_KEY` under GitHub Repo Settings → Secrets).
