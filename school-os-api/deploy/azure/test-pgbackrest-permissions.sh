#!/usr/bin/env bash
# Test pgBackRest/PostgreSQL effective identities and shared storage.
# Default mode is SIMULATED (Docker CLI stubbed). With --real, the same checks
# are executed against the actual staging containers and are labelled REAL.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"
MODE=simulated
[[ "${1:-}" == "--real" ]] && MODE=real
TMP="$(mktemp -d)"; export TMP
trap 'rm -rf "$TMP"' EXIT
BIN="$TMP/bin"; mkdir -p "$BIN"
APP="$TMP/app"; mkdir -p "$APP/pgbackrest" "$APP/pgbackrest-spool"
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\n' "$APP" > "$APP/.env.backup"
printf 'IMAGE_REF=ghcr.io/example/app@sha256:%064d\n' 0 > "$APP/.env.deploy"
printf 'POSTGRES_USER=postgres\nDB_ADMIN_USERNAME=postgres\nDB_USERNAME=school_app\nINIT_ADMIN_DB_USERNAME=admin_app\n' > "$APP/.env.database"
printf 'DB_USERNAME=school_app\nDB_PASSWORD=x\nADMIN_DB_USERNAME=admin_app\nADMIN_DB_PASSWORD=y\n' > "$APP/.env.runtime"
printf 'BESZEL_HUB_URL=http://100.113.111.23:8090\nBESZEL_AGENT_KEY=ssh-ed25519-test\nBESZEL_AGENT_TOKEN=test\n' > "$APP/.env.monitoring"
printf '# compose\n' > "$APP/docker-compose.yml"
printf '# overlay\n' > "$APP/docker-compose.backup.yml"
printf 'repo1-type=azure\n[school]\npg1-path=/var/lib/postgresql/18/docker\n' > "$APP/pgbackrest/pgbackrest.conf"
mkdir -p "$APP/pgbackrest-bin"; printf '#!/bin/sh\n' > "$APP/pgbackrest-bin/pgbackrest"; chmod +x "$APP/pgbackrest-bin/pgbackrest"

if [[ "$MODE" == "simulated" ]]; then
  cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
pgdata=/var/lib/postgresql/18/docker
spool=/var/lib/postgresql/pgbackrest-spool
marker="$TMP/marker"

if [[ "$args" == *"json .Config.Entrypoint"* ]]; then printf '["/entrypoint.sh"]\n'; exit 0; fi
if [[ "$args" == *"config --services"* ]]; then printf 'postgres\npgbackrest\n'; exit 0; fi
if [[ "$args" == *"State.Status"* ]]; then printf 'running\n'; exit 0; fi
if [[ "$args" == *"restart postgres"* ]]; then exit 0; fi

if [[ "$args" == *"PGBACKREST_CONFIG"* ]]; then printf '/etc/pgbackrest/pgbackrest.conf OK'; exit 0; fi
if [[ "$args" == *'printf "%s"'* && "$args" == *"PGDATA"* ]]; then printf '%s' "$pgdata"; exit 0; fi
if [[ "$args" == *"id -u postgres"* ]]; then printf '70\n'; exit 0; fi
if [[ "$args" == *"id -g postgres"* ]]; then printf '70\n'; exit 0; fi
if [[ "$args" == *"id -un"* ]]; then printf 'pgbackrest\n'; exit 0; fi
if [[ "$args" == *"id -u"* ]]; then printf '70\n'; exit 0; fi
if [[ "$args" == *"id -g"* ]]; then printf '70\n'; exit 0; fi
if [[ "$args" == *"stat -c %u:%g %a"* || "$args" == *"stat -c '%u:%g %a'"* || "$args" == *"stat -c \"%u:%g %a\""* ]]; then
  printf '70:70 700\n'; exit 0
fi
if [[ "$args" == *"PG_VERSION"* ]]; then printf '18\n'; exit 0; fi
if [[ "$args" == *"ldd"* ]]; then printf 'linux-vdso.so.1 =>  (0x0000)\nlibc.so.6 => /lib/libc.so.6\n'; exit 0; fi
if [[ "$args" == *"--version"* ]]; then printf 'pgBackRest 2.60.1\n'; exit 0; fi
if [[ "$args" == *"shared-spool"* && "$args" == *"printf ok"* ]]; then printf 'ok' > "$marker"; exit 0; fi
if [[ "$args" == *"shared-spool"* && "$args" == *"test -f"* ]]; then
  test -f "$marker" && grep -qx ok "$marker"; exit $?
fi
if [[ "$args" == *"shared-spool"* && "$args" == *"rm -f"* ]]; then rm -f "$marker"; exit 0; fi
if [[ "$args" == *"SHOW archive_mode"* ]]; then
  printf 'on\n60\n/opt/pgbackrest/pgbackrest --stanza=school --config=/etc/pgbackrest/pgbackrest.conf archive-push %%p\n%s\n3\n' "$pgdata"
  exit 0
fi
if [[ "$args" == *"ALTER SYSTEM"* || "$args" == *"pg_switch_wal"* ]]; then
  [[ "$args" == *"pg_switch_wal"* ]] && printf 'switched' > "$TMP/switched"
  exit 0
fi
if [[ "$args" == *"last_archived_wal"* ]]; then
  [[ -f "$TMP/switched" ]] && printf '000000010000000000000001\n'
  exit 0
fi
if [[ "$args" == *"stanza-create"* || "$args" == *"check"* ]]; then exit 0; fi
exit 0
STUB
  cat > "$BIN/id" <<'STUB'
#!/usr/bin/env bash
if [[ "$1" == "-u" ]]; then printf '0\n'; exit 0; fi
exec /usr/bin/id "$@"
STUB
  cat > "$BIN/chown" <<'STUB'
#!/usr/bin/env bash
exit 0
STUB
  chmod +x "$BIN"/*
  export PATH="$BIN:$PATH"
  echo "MODE: SIMULATED (Docker CLI stubbed; no real container was inspected)"
else
  command -v docker >/dev/null 2>&1 || { echo "FAIL: --real requires docker"; exit 1; }
  echo "MODE: REAL (actual Docker containers will be inspected)"
  echo "WARNING: --real runs the full configure-wal-archive.sh preflight, which"
  echo "         applies archive settings and RESTARTS PostgreSQL. Run only in a"
  echo "         controlled maintenance window on the staging host."
  APP="${APP_DIR:-/opt/school-os}"
fi

set +e
APP_DIR="$APP" bash "$HERE/configure-wal-archive.sh" > "$TMP/out" 2>&1
rc=$?
set -e
if [[ $rc -ne 0 ]]; then
  echo "FAIL identity/permission preflight rc=$rc"
  cat "$TMP/out"
  exit 1
fi
grep -q 'pgBackRest effective identity' "$TMP/out" \
  && echo "PASS effective identity verified" || { echo "FAIL no identity evidence"; cat "$TMP/out"; exit 1; }
grep -q 'reads PGDATA/PG_VERSION' "$TMP/out" \
  && echo "PASS PGDATA read verified" || { echo "FAIL no PGDATA read evidence"; exit 1; }
grep -q 'share one physical spool' "$TMP/out" \
  && echo "PASS shared spool verified" || { echo "FAIL no shared spool evidence"; exit 1; }
if [[ "$MODE" == "simulated" ]]; then
  echo "NOTE: simulated results do not prove real container permissions."
else
  # REAL UID/GID 70 access checks. These run a short-lived utility container as
  # 70:70; they do not start any application container and change nothing.
  BACKUP_ROOT="$(backup_require_env "$APP/.env.backup" BACKUP_ROOT 'backup config')"
  CONFIG_FILE="$BACKUP_ROOT/pgbackrest/pgbackrest.conf"
  BIN_DIR="$BACKUP_ROOT/pgbackrest-bin"
  SECRETS_FILE="$APP/.env.backup-secrets"
  for f in "$CONFIG_FILE" "$BIN_DIR/pgbackrest" "$SECRETS_FILE"; do
    [[ -f "$f" && ! -L "$f" ]] || { echo "FAIL missing file: $f"; exit 1; }
  done
  config_owner="$(stat -c '%u:%g %a' "$CONFIG_FILE")"
  [[ "$config_owner" == "0:0 644" ]] \
    || { echo "FAIL config must be root:root 0644 for UID 70, got $config_owner"; exit 1; }
  bin_owner="$(stat -c '%u:%g %a' "$BIN_DIR/pgbackrest")"
  [[ "$bin_owner" == "0:0 755" ]] \
    || { echo "FAIL binary must be root:root 0755 for UID 70, got $bin_owner"; exit 1; }
  PINNED='alpine@sha256:f59abe656b692d901e184be3445e084786602108599d2a51d229c0f5a48c71bf'
  docker run --rm -u 70:70 \
    -v "$BACKUP_ROOT/pgbackrest:/etc/pgbackrest:ro" \
    -v "$BIN_DIR:/opt/pgbackrest:ro" \
    "$PINNED" sh -c 'test -r /etc/pgbackrest/pgbackrest.conf && test -x /opt/pgbackrest/pgbackrest' \
    || { echo "FAIL UID 70 cannot read config or execute pgbackrest"; exit 1; }
  echo "PASS real UID 70 reads config and executes pgbackrest"
  docker run --rm -u 70:70 -v "$SECRETS_FILE:/secrets:ro" "$PINNED" \
    sh -c 'test ! -r /secrets' \
    || { echo "FAIL UID 70 can read backup secrets"; exit 1; }
  echo "PASS real UID 70 cannot read backup secrets"
  echo "NOTE: REAL container permission checks executed against the staging host."
fi
echo "ALL PGBACKREST PERMISSION CHECKS PASSED ($MODE)"
