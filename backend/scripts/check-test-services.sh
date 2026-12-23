#!/usr/bin/env sh
set -eu

COMPOSE_FILE="docker-compose.test.yml"

docker compose -f "$COMPOSE_FILE" exec -T postgres pg_isready -U joyo_test -d joyo_test
REDIS_REPLY="$(docker compose -f "$COMPOSE_FILE" exec -T redis redis-cli ping | tr -d '\r')"
if [ "$REDIS_REPLY" != "PONG" ]; then
  echo "Redis test service did not return PONG" >&2
  exit 1
fi

echo "Local PostgreSQL and Redis test services are healthy."
