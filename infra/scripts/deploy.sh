#!/usr/bin/env bash
set -euo pipefail
COMPOSE_FILE="${COMPOSE_FILE:-infra/docker-compose.deploy.yml}"
echo "[deploy] Validating compose config..."
docker compose -f "$COMPOSE_FILE" config --quiet
echo "[deploy] Pulling/building images and starting stack..."
docker compose -f "$COMPOSE_FILE" up -d --build
echo "[deploy] Waiting for backend health..."
for i in $(seq 1 30); do
  if docker compose -f "$COMPOSE_FILE" exec -T backend curl -fsS http://127.0.0.1:8888/actuator/health >/dev/null 2>&1; then
    echo "[deploy] Backend healthy!"
    exit 0
  fi
  sleep 3
done
echo "[deploy] Health check failed — inspect logs via: docker compose -f $COMPOSE_FILE logs backend" >&2
exit 1
