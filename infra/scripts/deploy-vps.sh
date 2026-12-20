#!/usr/bin/env bash
# Automated VPS Deploy with MySQL pre-deploy backup, healthcheck & Auto-Rollback (SPEC §8.3)
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/edu-app}"
COMPOSE_FILE="${APP_DIR}/infra/docker-compose.prod.yml"
ENV_FILE="${APP_DIR}/.env.prod"
DEPLOY_ENV="${APP_DIR}/.env.deploy"
NEW_TAG="${1:?Usage: deploy-vps.sh <image-tag>}"
HEALTH_URL="http://127.0.0.1:8080/actuator/health"
MAX_WAIT_SECONDS=90

cd "${APP_DIR}"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "ERROR: Missing ${ENV_FILE}" >&2
  exit 1
fi

PREVIOUS_TAG="latest"
if [[ -f "${DEPLOY_ENV}" ]]; then
  PREVIOUS_TAG="$(grep -E '^IMAGE_TAG=' "${DEPLOY_ENV}" | cut -d= -f2- || echo "latest")"
fi
echo "==> Previous IMAGE_TAG: ${PREVIOUS_TAG}"
echo "==> Deploying IMAGE_TAG: ${NEW_TAG}"

# Step 1: Pre-deploy MySQL backup
echo "==> Creating pre-deploy MySQL backup..."
bash "${APP_DIR}/infra/scripts/backup-mysql.sh" "pre_deploy_${NEW_TAG}" || echo "WARN: Pre-deploy backup skipped (first deploy or mysql not running yet)."

# Step 2: Update tag and pull images
cat > "${DEPLOY_ENV}" <<EOF
IMAGE_TAG=${NEW_TAG}
EOF

set -a
source "${ENV_FILE}"
source "${DEPLOY_ENV}"
set +a

docker compose --env-file "${ENV_FILE}" --env-file "${DEPLOY_ENV}" -f "${COMPOSE_FILE}" pull backend web
docker compose --env-file "${ENV_FILE}" --env-file "${DEPLOY_ENV}" -f "${COMPOSE_FILE}" up -d --no-deps backend web

# Step 3: Healthcheck polling
echo "==> Polling ${HEALTH_URL} (timeout ${MAX_WAIT_SECONDS}s)..."
ELAPSED=0
HEALTHY=0
while (( ELAPSED < MAX_WAIT_SECONDS )); do
  if curl -sf "${HEALTH_URL}" | grep -q '"status":"UP"'; then
    HEALTHY=1
    break
  fi
  sleep 5
  ELAPSED=$((ELAPSED + 5))
  echo "    Waiting for backend health... (${ELAPSED}s)"
done

if (( HEALTHY == 1 )); then
  echo "==> Deploy SUCCEEDED for tag ${NEW_TAG}"
  docker image prune -f >/dev/null 2>&1 || true
  exit 0
fi

# Step 4: Auto-rollback on failure
echo "ERROR: Healthcheck failed after ${MAX_WAIT_SECONDS}s! Rolling back to ${PREVIOUS_TAG}..." >&2
cat > "${DEPLOY_ENV}" <<EOF
IMAGE_TAG=${PREVIOUS_TAG}
EOF
set -a
source "${DEPLOY_ENV}"
set +a

docker compose --env-file "${ENV_FILE}" --env-file "${DEPLOY_ENV}" -f "${COMPOSE_FILE}" up -d --no-deps backend web
echo "==> Rollback triggered to ${PREVIOUS_TAG}. Recent failed backend logs:" >&2
docker logs --tail 80 edu-backend-prod >&2 || true
exit 1
