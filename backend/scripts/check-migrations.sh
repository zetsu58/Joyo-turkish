#!/bin/sh
set -eu

ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
MIGRATIONS="$ROOT/prisma/migrations"
LOCK="$MIGRATIONS/migration_lock.toml"

fail() {
  printf 'Migration check failed: %s\n' "$1" >&2
  exit 1
}

[ -d "$MIGRATIONS" ] || fail "prisma/migrations directory is missing"
[ -f "$LOCK" ] || fail "migration_lock.toml is missing"
grep -Eq '^provider[[:space:]]*=[[:space:]]*"postgresql"$' "$LOCK" || fail "migration provider is not postgresql"

previous=""
count=0
for dir in "$MIGRATIONS"/*; do
  [ -d "$dir" ] || continue
  name="$(basename "$dir")"
  printf '%s\n' "$name" | grep -Eq '^[0-9]{14}_[a-z0-9_]+$' || fail "invalid migration directory name: $name"
  timestamp="${name%%_*}"
  if [ -n "$previous" ] && [ "$timestamp" = "$previous" ]; then
    fail "duplicate migration timestamp: $timestamp"
  fi
  previous="$timestamp"
  sql="$dir/migration.sql"
  [ -s "$sql" ] || fail "missing or empty migration.sql in $name"
  count=$((count + 1))
done

[ "$count" -gt 0 ] || fail "no migration directories found"
printf 'Migration structure OK: %s migration(s), PostgreSQL provider. No database was contacted.\n' "$count"
