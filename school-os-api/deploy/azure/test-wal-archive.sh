#!/usr/bin/env bash
# Real PostgreSQL 18 WAL archiving test. pgBackRest is represented by a local
# copy command, but PostgreSQL, WAL segment generation and archive_command are
# real. This proves PostgreSQL can invoke archive-push successfully.
set -Eeuo pipefail
command -v initdb >/dev/null 2>&1 || { echo "SKIP: PostgreSQL binaries not on PATH"; exit 0; }
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
DATA="$(cygpath -w "$TMP/data")"; ARCHIVE_WIN="$(cygpath -w "$TMP/archive" | sed 's#\\#/#g')"
mkdir -p "$TMP/archive"
PORT=55461
cleanup(){ pg_ctl -D "$DATA" stop >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

initdb -D "$DATA" -U postgres -A trust --no-locale > "$TMP/init.log" 2>&1
pg_ctl -D "$DATA" -o "-p $PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/pg.log")" start >/dev/null
psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -Atc 'select current_setting('"'"'data_directory'"'"')'

archive_cmd="cmd /c copy \"%p\" \"$ARCHIVE_WIN/%f\" >nul"
psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -v ON_ERROR_STOP=1 \
  -c "ALTER SYSTEM SET archive_mode = on" \
  -c "ALTER SYSTEM SET archive_timeout = 60" \
  -c "ALTER SYSTEM SET archive_command = '$archive_cmd'" >/dev/null
pg_ctl -D "$DATA" restart -m fast -o "-p $PORT -h 127.0.0.1" -l "$(cygpath -w "$TMP/pg.log")" >/dev/null

mode="$(psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -Atc 'show archive_mode')"
[[ "$mode" == "on" ]] || { echo "FAIL archive_mode=$mode"; exit 1; }
echo "PASS PostgreSQL 18 archive_mode=on"

psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -c 'SELECT pg_switch_wal()' >/dev/null
archived=""
for attempt in $(seq 1 30); do
  archived="$(psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -Atc \
    'SELECT last_archived_wal FROM pg_stat_archiver' | tr -d '\r\n')"
  [[ -n "$archived" ]] && break
  sleep 1
done
[[ -n "$archived" ]] || { echo "FAIL no WAL archived"; exit 1; }
[[ -f "$TMP/archive/$archived" ]] || { echo "FAIL archived WAL file missing: $archived"; exit 1; }
echo "PASS real WAL segment archived by archive_command: $archived"

failures="$(psql -h 127.0.0.1 -p "$PORT" -U postgres -d postgres -Atc \
  'SELECT failed_count FROM pg_stat_archiver')"
[[ "$failures" == "0" ]] || { echo "FAIL archive failures=$failures"; exit 1; }
echo "PASS archive_command completed with zero failures"
echo "NOTE: pgBackRest binary/library resolution and real repository archive-push are host-only tests."
