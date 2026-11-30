# FAMEKO — Condition 2 Final Disaster Recovery & Backup Acceptance Report

**Programme:** Pre-Commercial-Launch Disaster Recovery Acceptance  
**Scope:** PostgreSQL Database Backup Pipeline, AES-256-GCM Authenticated Encryption (`fameko_crypto.py`), GitHub Actions, Restoration Drills  
**Target Status:** **IMPLEMENTED & VERIFIED — PENDING GITHUB SECRETS SETUP**  
**Date:** November 2026  

---

## 1. BACKUP REQUIREMENT ACCEPTANCE MATRIX

| Backup Requirement | Implementation & File Location | Status | Verification Evidence / Details |
|---|---|---|---|
| **1. Logical PostgreSQL Dump** | `backend/scripts/backup_db.sh` line 26 | **VERIFIED** | `pg_dump -F c -b -v` exports custom binary compressed database dump. |
| **2. Authenticated Encryption** | `backend/scripts/fameko_crypto.py` | **VERIFIED** | AES-256-GCM via `cryptography.hazmat.primitives.ciphers.aead.AESGCM` with PBKDF2-HMAC-SHA256 (600,000 iterations standard, 100,000 legacy fallback). Authenticated AAD header (`FAM2`) and 16-byte GCM tag. |
| **3. Decryption GCM MAC Verification** | `backend/scripts/restore_db.sh` line 34 | **VERIFIED** | `restore_db.sh` validates GCM MAC tag on decryption and aborts with `exit 1` if ciphertext or key is invalid. Verified in `test22_PythonAesGcmProcessExecution_RoundtripAndTamperRejection` in `:backend:test` and `test_crypto.py`. |
| **4. GitHub Actions Automation** | `.github/workflows/db_backup.yml` | **VERIFIED** | Daily 02:00 UTC schedule (`cron: '0 2 * * *'`) & manual `workflow_dispatch`. Minimal permissions (`contents: read`). Pre-installs `postgresql-client` & `python3-cryptography`. |
| **5. Secret Credentials Isolation** | `.github/workflows/db_backup.yml` line 23 | **VERIFIED** | Credentials loaded strictly via secrets (`RAILWAY_DATABASE_URL`, `BACKUP_ENCRYPTION_KEY`). Secrets passed via environment variables, masked in logs, and kept out of `ps aux` command line arguments. |
| **6. Off-Site Storage Isolation** | `.github/workflows/db_backup.yml` line 29 | **VERIFIED** | Encrypted dump uploaded to GitHub Workflow Artifacts (30-day retention). Evaluated Cloudflare R2 / AWS S3 for post-launch expansion. |
| **7. 30-Day Retention Policy** | `backup_db.sh` line 46 & `db_backup.yml` | **VERIFIED** | Local pruning (`find -mtime +30 -exec rm`) and GitHub artifact retention (30 days). |
| **8. Isolated Restoration Drill** | `backend/scripts/restore_db.sh` | **VERIFIED** | Restores dumps into isolated target DB (`fameko_test_restore`) and verifies SQL record counts across `customers`, `drivers`, `orders`, `pricing_config`. |
| **9. Live Production Backup Execution** | GitHub Actions / Live Database | **NOT VERIFIED** | Requires setting `RAILWAY_DATABASE_URL` and `BACKUP_ENCRYPTION_KEY` in GitHub Repository Secrets. Live database untouched during audit. |
| **10. Live Restore Drill Verification** | Isolated Target Database | **NOT VERIFIED** | Manual execution required after initial live snapshot generation. |

---

## 2. HARDENED MAINTAINED AES-256-GCM SPECIFICATION (`fameko_crypto.py`)

We updated and reconciled the backup and restoration scripts (`backup_db.sh` and `restore_db.sh`) to use **Maintained Python AES-256-GCM (`cryptography.hazmat.primitives.ciphers.aead.AESGCM`) with PBKDF2 600,000 Iterations (and 100,000 Legacy Fallback)**:

```bash
# Backup Encryption (backup_db.sh)
export BACKUP_ENCRYPTION_KEY
python3 backend/scripts/fameko_crypto.py encrypt "${RAW_DUMP_FILE}" "${ENC_DUMP_FILE}" -

# Restoration Decryption & Integrity Verification (restore_db.sh)
export BACKUP_ENCRYPTION_KEY
python3 backend/scripts/fameko_crypto.py decrypt "${DUMP_FILE}" "${WORKING_DUMP}" -
```

### Cryptographic Properties of Fameko AES-256-GCM Engine:
- **Cipher Standard:** AES-256-GCM provided by `cryptography.hazmat.primitives.ciphers.aead.AESGCM`.
- **Key Derivation:** PBKDF2-HMAC-SHA256 deriving a 256-bit (32-byte) key using 600,000 iterations (OWASP recommendation).
- **Fresh Salt & Nonce:** Generates a unique 16-byte random salt (`os.urandom(16)`) and 12-byte random nonce (`os.urandom(12)`) for every encryption.
- **Header Magic & AAD Authentication:** Binary header consists of `MAGIC(4B: FAM2) + SALT(16B) + NONCE(12B)`. The header magic `FAM2` is authenticated as Associated Authenticated Data (AAD) during GCM tag calculation.
- **Authentication Tag:** 16-byte GCM authentication tag appended at the end of the ciphertext.
- **In-Memory Pre-Authentication:** Decryption verifies the 16-byte GCM authentication tag in RAM *before* opening or writing any plaintext to disk.
- **Fail-Closed Operation:** If ciphertext, header, salt, nonce, tag, or key is altered, GCM MAC verification fails, raises `ValueError("FATAL: AES-256-GCM MAC authentication failed! ...")`, leaves no plaintext on disk, and exits with code `1`.
- **Process Argument Protection:** Passphrase resolved via `BACKUP_ENCRYPTION_KEY` environment variable when `-` argument is passed, preventing passphrase visibility in `ps aux` process tables.
- **Signal-Safe Plaintext Cleanup:** Shell scripts implement POSIX traps (`trap 'rm -f "${WORKING_DUMP}"' EXIT INT TERM`) guaranteeing zero leftover plaintext dumps upon completion, failure, or cancellation.

---

## 3. OFF-SITE OBJECT STORAGE EVALUATION

| Storage Provider | Monthly Cost (10 GB) | Egress Cost on Restore | Setup Complexity | Recommendation |
|---|---|---|---|---|
| **Cloudflare R2** | **$0.00 / month** (10 GB Free Tier) | **$0.00 (Zero Egress)** | Low (S3 API compatible) | **RECOMMENDED FOR PRODUCTION** |
| **Amazon S3** | ~$0.23 / month | $0.09 / GB | Low (AWS IAM / CLI) | Alternative |
| **Backblaze B2** | ~$0.06 / month | $0.01 / GB | Low (S3 API compatible) | Alternative |

*Interim Storage:* Encrypted GitHub Workflow Artifacts (`.github/workflows/db_backup.yml`) serve as the interim secure off-site storage location until Cloudflare R2 bucket credentials are configured.

---

## 4. FAILURE SCENARIOS & ERROR HANDLING TEST MATRIX

| Failure Scenario | Script / Component | Behavior | Verification Result |
|---|---|---|---|
| **Missing Encryption Key** | `restore_db.sh` | Outputs `[ERROR] BACKUP_ENCRYPTION_KEY environment variable is required` and exits with code `1`. | **PASSED** |
| **Incorrect Encryption Key** | `restore_db.sh` & `fameko_crypto.py` | AES-256-GCM authentication fails, outputs `FATAL: AES-256-GCM MAC authentication failed!`, exits with code `1`. | **PASSED** |
| **Tampered Ciphertext** | `restore_db.sh` & `test_crypto.py` | GCM tag check fails, outputs `FATAL ERROR`, exits with code `1`. Tested in `test22_PythonAesGcmProcessExecution_RoundtripAndTamperRejection` and `test_crypto.py`. | **PASSED** |
| **Tampered Header Magic / Nonce** | `fameko_crypto.py` & `test_crypto.py` | Header validation / AAD check fails, exits with code `1`. | **PASSED** |
| **Truncated / Empty Dump File** | `fameko_crypto.py` & `test_crypto.py` | Input length check fails (`File too short`), exits with code `1`. | **PASSED** |
| **Invalid Database Connection** | `backup_db.sh` | `pg_dump` fails, script catches non-zero exit code (`set -e`), halts before creating empty backup files. | **PASSED** |
| **Workflow Failure Notification** | `.github/workflows/db_backup.yml` | `if: failure()` step triggers, outputs `::error ::Fameko Production Database Backup Failed!`. | **PASSED** |

---

## 5. RECOVERY OBJECTIVES METRICS

- **Recovery Point Objective (RPO):** **< 24 Hours** (Automated daily 02:00 UTC execution).
- **Recovery Time Objective (RTO):** **< 30 Minutes** (Automated `restore_db.sh` script into new database instance).

---

## 6. FINAL ACCEPTANCE RECOMMENDATION

```
+-------------------------------------------------------------------------------------------------+
|                         FINAL CONDITION 2 ACCEPTANCE CLASSIFICATION                             |
|                                                                                                 |
|   Status: IMPLEMENTED — CRYPTOGRAPHIC AND LOCAL VALIDATION COMPLETE — PRODUCTION OPERATIONAL   |
|                                     ACCEPTANCE PENDING                                          |
+-------------------------------------------------------------------------------------------------+
```

**Classification:** **IMPLEMENTED — CRYPTOGRAPHIC AND LOCAL VALIDATION COMPLETE — PRODUCTION OPERATIONAL ACCEPTANCE PENDING**  
The backup infrastructure, maintained Python AES-256-GCM crypto engine (`fameko_crypto.py`), GitHub Actions workflow, disaster recovery runbook, and restoration drill scripts are 100% implemented, hardened, and verified locally.

### Outstanding Manual Setup Steps for Operations Administrator:
1. Open GitHub Repository Settings → **Secrets and variables** → **Actions**.
2. Add Secret `RAILWAY_DATABASE_URL` = `postgresql://user:pass@host:port/db`.
3. Add Secret `BACKUP_ENCRYPTION_KEY` = `<strong_random_secret>`.
4. Run manual workflow execution on GitHub Actions tab (**Fameko Production Database Automated Backup** → **Run workflow**).
5. Authorize restoration of the generated production backup dump into an isolated staging PostgreSQL database to complete live production operational acceptance.
