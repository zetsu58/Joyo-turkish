#!/bin/sh
set -eu

SOURCE="$(CDPATH= cd -- "$(dirname -- "$0")/check-migrations.sh" && pwd)/check-migrations.sh"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT HUP INT TERM
PASS=0
FAIL=0

setup() {
  rm -rf "$TMP/case"
  mkdir -p "$TMP/case/scripts" "$TMP/case/prisma/migrations"
  cp "$SOURCE" "$TMP/case/scripts/check-migrations.sh"
  printf 'provider = "postgresql"\n' > "$TMP/case/prisma/migrations/migration_lock.toml"
}

expect_pass() {
  label="$1"
  if (cd "$TMP/case" && sh scripts/check-migrations.sh >/dev/null 2>&1); then
    PASS=$((PASS + 1))
  else
    printf 'FAIL: %s (expected success)\n' "$label"
    FAIL=$((FAIL + 1))
  fi
}

expect_fail() {
  label="$1"
  if (cd "$TMP/case" && sh scripts/check-migrations.sh >/dev/null 2>&1); then
    printf 'FAIL: %s (expected failure)\n' "$label"
    FAIL=$((FAIL + 1))
  else
    PASS=$((PASS + 1))
  fi
}

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first" "$TMP/case/prisma/migrations/202612020001_second"
: > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
: > "$TMP/case/prisma/migrations/202612020001_second/migration.sql"
expect_pass "valid migration set"

setup
rm "$TMP/case/prisma/migrations/migration_lock.toml"
expect_fail "missing lock file"

setup
printf 'provider = "sqlite"\n' > "$TMP/case/prisma/migrations/migration_lock.toml"
expect_fail "wrong provider"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
expect_fail "missing migration SQL"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf '   \n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
expect_fail "empty migration SQL"

setup
mkdir -p "$TMP/case/prisma/migrations/not-a-timestamp"
printf 'SELECT 1;\n' > "$TMP/case/prisma/migrations/not-a-timestamp/migration.sql"
expect_fail "invalid migration directory name"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first" "$TMP/case/prisma/migrations/202612010001_second"
printf 'SELECT 1;\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
printf 'SELECT 2;\n' > "$TMP/case/prisma/migrations/202612010001_second/migration.sql"
expect_fail "duplicate migration timestamp"

setup
rm -f "$TMP/case/prisma/migrations/migration_lock.toml"
rmdir "$TMP/case/prisma/migrations"
expect_fail "missing migrations directory"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
expect_pass "single valid migration"


setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_good_name"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_good_name/migration.sql"
expect_pass "underscores accepted"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_UPPER"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_UPPER/migration.sql"
expect_fail "uppercase suffix rejected"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_bad!"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_bad!/migration.sql"
expect_fail "punctuation rejected"

setup
mkdir -p "$TMP/case/prisma/migrations/20261201001_short"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/20261201001_short/migration.sql"
expect_fail "short timestamp rejected"

setup
mkdir -p "$TMP/case/prisma/migrations/202612020001_second" "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 2;\\n' > "$TMP/case/prisma/migrations/202612020001_second/migration.sql"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
expect_pass "out-of-order creation sorted lexically"

setup
mkdir -p "$TMP/case/prisma/migrations/notes"
expect_fail "non-timestamp folder rejected"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
printf 'ignored\\n' > "$TMP/case/prisma/migrations/README.txt"
expect_pass "non-directory files ignored"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
printf 'provider = "mysql"\\n' > "$TMP/case/prisma/migrations/migration_lock.toml"
expect_fail "mysql provider rejected"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
printf 'provider = "postgresql"\\nextra = true\\n' > "$TMP/case/prisma/migrations/migration_lock.toml"
expect_pass "extra lock metadata tolerated"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/migration.sql"
expect_pass "valid migration with minimal SQL"

setup
mkdir -p "$TMP/case/prisma/migrations/202612010001_first"
printf 'SELECT 1;\\n' > "$TMP/case/prisma/migrations/202612010001_first/other.sql"
expect_fail "wrong SQL filename rejected"

printf 'Migration checker tests: %s passed, %s failed.\n' "$PASS" "$FAIL"
[ "$FAIL" -eq 0 ]
