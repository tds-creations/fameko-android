#!/usr/bin/env bash
# ==============================================================================
# FAMEKO — ISOLATED DATABASE RESTORATION & INTEGRITY VERIFICATION SCRIPT
# ==============================================================================
# WARNING: NEVER run this script against the live production database!
# Usage: ./restore_db.sh /path/to/backup.dump [target_db_name]
# ==============================================================================

set -euo pipefail

DUMP_FILE="${1:-}"
TARGET_DB="${2:-fameko_test_restore}"

if [ -z "${DUMP_FILE}" ] || [ ! -f "${DUMP_FILE}" ]; then
    echo "[ERROR] Dump file not specified or file does not exist."
    echo "Usage: ./restore_db.sh /path/to/backup.dump [target_db_name]"
    exit 1
fi

echo "[WARNING] Initializing restoration drill into target ISOLATED database: ${TARGET_DB}"

WORKING_DUMP="${DUMP_FILE}"

# Decrypt if file ends with .enc using Maintained Python AES-256-GCM
if [[ "${DUMP_FILE}" == *.enc ]]; then
    if [ -z "${BACKUP_ENCRYPTION_KEY:-}" ]; then
        echo "[ERROR] BACKUP_ENCRYPTION_KEY environment variable is required to decrypt .enc backup."
        exit 1
    fi

    SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
    PYTHON_CMD="python3"
    if ! command -v python3 &> /dev/null; then PYTHON_CMD="python"; fi
    WORKING_DUMP="/tmp/fameko_decrypted_temp_$$.dump"

    # Ensure temporary plaintext file is cleaned up on exit or signal
    trap 'rm -f "${WORKING_DUMP}"' EXIT INT TERM

    echo "[INFO] Decrypting ${DUMP_FILE} with Maintained AES-256-GCM..."
    export BACKUP_ENCRYPTION_KEY
    if ! "${PYTHON_CMD}" "${SCRIPT_DIR}/fameko_crypto.py" decrypt "${DUMP_FILE}" "${WORKING_DUMP}" -; then
        echo "[FATAL ERROR] Decryption failed or AES-256-GCM MAC tag authentication check failed!"
        rm -f "${WORKING_DUMP}"
        exit 1
    fi
fi

DB_HOST="${TARGET_DB_HOST:-localhost}"
DB_PORT="${TARGET_DB_PORT:-5432}"
DB_USER="${TARGET_DB_USER:-postgres}"

echo "[INFO] Recreating target database ${TARGET_DB} on ${DB_HOST}:${DB_PORT}..."
PGPASSWORD="${TARGET_DB_PASS:-}" dropdb -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" --if-exists "${TARGET_DB}" || true
PGPASSWORD="${TARGET_DB_PASS:-}" createdb -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" "${TARGET_DB}"

echo "[INFO] Executing pg_restore into ${TARGET_DB}..."
PGPASSWORD="${TARGET_DB_PASS:-}" pg_restore -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" -d "${TARGET_DB}" -v "${WORKING_DUMP}" || true

echo "[INFO] Running Schema and Data Integrity Verification Queries..."
PGPASSWORD="${TARGET_DB_PASS:-}" psql -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" -d "${TARGET_DB}" -c "
SELECT 'customers' AS entity, COUNT(*) FROM customers
UNION ALL
SELECT 'drivers' AS entity, COUNT(*) FROM drivers
UNION ALL
SELECT 'orders' AS entity, COUNT(*) FROM orders
UNION ALL
SELECT 'pricing_config' AS entity, COUNT(*) FROM pricing_config;
"

# Clean up decrypted temp file if created
if [[ "${DUMP_FILE}" == *.enc ]]; then
    rm -f "${WORKING_DUMP}"
fi

echo "[SUCCESS] Restoration drill and database integrity verification completed."
