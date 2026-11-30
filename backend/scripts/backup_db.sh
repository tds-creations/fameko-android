#!/usr/bin/env bash
# ==============================================================================
# FAMEKO — PRODUCTION POSTGRESQL AUTOMATED BACKUP SCRIPT
# ==============================================================================
# Usage: ./backup_db.sh [/path/to/backup/dir]
# Credentials are read strictly from environment variables: DATABASE_URL, DB_USER, DB_PASS, DB_HOST, DB_PORT, DB_NAME, BACKUP_ENCRYPTION_KEY
# ==============================================================================

set -euo pipefail

BACKUP_DIR="${1:-/tmp/fameko_backups}"
mkdir -p "${BACKUP_DIR}"

TIMESTAMP=$(date +"%Y%m%d_%H%M%S")
RAW_DUMP_FILE="${BACKUP_DIR}/fameko_db_backup_${TIMESTAMP}.dump"
ENC_DUMP_FILE="${RAW_DUMP_FILE}.enc"

# Ensure temporary raw plaintext dump file is cleaned up on exit or interruption
trap 'rm -f "${RAW_DUMP_FILE}"' EXIT INT TERM

echo "[INFO] Starting Fameko PostgreSQL Backup at $(date)..."

# Extract database parameters if DATABASE_URL is set
if [ -n "${DATABASE_URL:-}" ]; then
    echo "[INFO] Using DATABASE_URL connection parameter."
    pg_dump --dbname="${DATABASE_URL}" -F c -b -v -f "${RAW_DUMP_FILE}"
else
    DB_HOST="${DB_HOST:-localhost}"
    DB_PORT="${DB_PORT:-5432}"
    DB_NAME="${DB_NAME:-fameko_prod}"
    DB_USER="${DB_USER:-postgres}"

    echo "[INFO] Exporting PostgreSQL schema and data from ${DB_HOST}:${DB_PORT}/${DB_NAME}..."
    PGPASSWORD="${DB_PASS:-}" pg_dump -h "${DB_HOST}" -p "${DB_PORT}" -U "${DB_USER}" -d "${DB_NAME}" -F c -b -v -f "${RAW_DUMP_FILE}"
fi

echo "[INFO] Backup created successfully: ${RAW_DUMP_FILE} ($(du -sh "${RAW_DUMP_FILE}" | cut -f1))"

# Encrypt backup at rest using Maintained Python AES-256-GCM (PBKDF2 600k) if BACKUP_ENCRYPTION_KEY is provided
if [ -n "${BACKUP_ENCRYPTION_KEY:-}" ]; then
    SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
    PYTHON_CMD="python3"
    if ! command -v python3 &> /dev/null; then PYTHON_CMD="python"; fi
    echo "[INFO] Encrypting backup with Maintained AES-256-GCM (PBKDF2 600k iterations)..."
    export BACKUP_ENCRYPTION_KEY
    "${PYTHON_CMD}" "${SCRIPT_DIR}/fameko_crypto.py" encrypt "${RAW_DUMP_FILE}" "${ENC_DUMP_FILE}" -
    rm -f "${RAW_DUMP_FILE}"
    echo "[INFO] Authenticated encrypted backup created successfully: ${ENC_DUMP_FILE}"
fi

# Retention Policy: Prune backups older than 30 days
echo "[INFO] Applying retention policy (30 days)..."
find "${BACKUP_DIR}" -type f \( -name "fameko_db_backup_*.dump" -o -name "fameko_db_backup_*.dump.enc" \) -mtime +30 -exec rm -vf {} \;

echo "[SUCCESS] Fameko Database Backup process completed."
