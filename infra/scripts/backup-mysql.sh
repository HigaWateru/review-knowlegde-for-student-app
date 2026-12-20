#!/usr/bin/env bash
# Daily MySQL 8.0 backup with 14-day local retention (SPEC §8.4)
# Cron example (02:00 UTC+7): 0 19 * * * /opt/edu-app/infra/scripts/backup-mysql.sh daily
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/edu-app}"
ENV_FILE="${APP_DIR}/.env.prod"
BACKUP_DIR="${BACKUP_DIR:-/opt/edu-app/backups}"
LABEL="${1:-daily}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
TIMESTAMP="$(date -u +%Y%m%d_%H%M%S)"
OUT_FILE="${BACKUP_DIR}/edu_review_${LABEL}_${TIMESTAMP}.sql.gz"

mkdir -p "${BACKUP_DIR}"

if [[ -f "${ENV_FILE}" ]]; then
  set -a
  source "${ENV_FILE}"
  set +a
fi

docker exec edu-mysql-prod sh -c \
  "mysqldump --single-transaction --routines --triggers -uroot -p\"\$MYSQL_ROOT_PASSWORD\" \"${DB_NAME:-edu_review}\"" \
  | gzip > "${OUT_FILE}"

echo "==> Backup saved: ${OUT_FILE} ($(du -h "${OUT_FILE}" | cut -f1))"

# Remove local backups older than RETENTION_DAYS
find "${BACKUP_DIR}" -name "edu_review_*.sql.gz" -type f -mtime +"${RETENTION_DAYS}" -delete
