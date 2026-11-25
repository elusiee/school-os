#!/usr/bin/env bash
# Regression tests for the backup implementation review findings:
# encrypted-only manifest verification, every recovery mount positively
# validated, and PITR failing closed when production is running on the host.
# Docker/Azure are mocked; PG data uses disposable local files only.
set -Eeuo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TMP="$(mktemp -d)"; export TMP
BIN="$TMP/bin"; mkdir -p "$BIN"
fails=0
ok(){ echo "PASS  $*"; }
bad(){ echo "FAIL  $*"; fails=$((fails+1)); }

# shellcheck source=backup-lib.sh
source "$HERE/backup-lib.sh"

cat > "$BIN/gpg" <<'STUB'
#!/usr/bin/env bash
# Deterministic fake encryption: prepend a marker; checksums are still computed
# over the real bytes, so verification logic is exercised, not bypassed.
args="$*"
case "$args" in
  *--encrypt*)
    out=""; input=""
    while [[ $# -gt 0 ]]; do
      case "$1" in --output) out="$2"; shift 2 ;; *) input="$1"; shift ;; esac
    done
    printf 'FAKEGPG:' > "$out"; cat "$input" >> "$out"; exit 0 ;;
  *--list-packets*) exit 0 ;;
  *) exit 0 ;;
esac
STUB
chmod +x "$BIN/gpg"
export PATH="$BIN:$PATH"

# --- B: published encrypted-only manifest can verify the published set
set_dir="$TMP/set"; mkdir -p "$set_dir"
printf 'dump-one' > "$set_dir/school_db.dump"
printf 'dump-two' > "$set_dir/school_admin_db.dump"
manifest="$set_dir/manifest.txt"; : > "$manifest"
backup_manifest_add "$manifest" BACKUP_KIND logical
for name in school_db school_admin_db; do
  backup_manifest_add_file "$manifest" "$name" "$set_dir/${name}.dump"
  backup_encrypt "$set_dir/${name}.dump" "$set_dir/${name}.dump.gpg" test-recipient
  safe="enc_${name}_dump"
  backup_manifest_add_file "$manifest" "$safe" "$set_dir/${name}.dump.gpg"
done
backup_manifest_add "$manifest" ENCRYPTED_FILES 'school_db.dump.gpg school_admin_db.dump.gpg'
backup_manifest_add "$manifest" BACKUP_STATUS complete
rm -f "$set_dir"/*.dump

set +e
VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest" >/dev/null 2>&1
rc=$?; set -e
[[ $rc -eq 0 ]] && ok "encrypted-only manifest verifies published artifacts" || bad "published manifest rejected rc=$rc"

cp "$manifest" "$TMP/manifest.good"
printf 'tampered' >> "$set_dir/school_db.dump.gpg"
set +e
( VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest" ) >/dev/null 2>&1
rc=$?; set -e
[[ $rc -ne 0 ]] && ok "tampered encrypted artifact fails checksum" || bad "tampered artifact accepted"
cp "$TMP/manifest.good" "$manifest"
printf 'data' > "$set_dir/school_db.dump.gpg"

rm -f "$set_dir/school_admin_db.dump.gpg"
set +e
( VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest" ) >/dev/null 2>&1
rc=$?; set -e
[[ $rc -ne 0 ]] && ok "missing published encrypted artifact fails verification" || bad "missing artifact accepted"
printf 'FAKEGPG:dump-two' > "$set_dir/school_admin_db.dump.gpg"

grep -v '^ENCRYPTED_FILES=' "$TMP/manifest.good" > "$manifest"
set +e
( VERIFY_ENCRYPTED_ONLY=1 backup_verify_manifest "$manifest" ) >/dev/null 2>&1
rc=$?; set -e
[[ $rc -ne 0 ]] && ok "manifest without ENCRYPTED_FILES list is rejected" || bad "incomplete manifest accepted"
cp "$TMP/manifest.good" "$manifest"

# --- C: every recovery-container volume must be positively validated
cat > "$BIN/id" <<'STUB'
#!/usr/bin/env bash
[[ "$1" == "-u" ]] && { printf '0\n'; exit 0; }
exec /usr/bin/id "$@"
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *".Labels"* ]]; then
  case "$args" in
    *"recovery.created-by"*) printf 'backup-dr\n' ;;
    *"recovery.role"*) printf '%s\n' "${TEST_ROLE:-logical-db}" ;;
    *) printf 'true\n' ;;
  esac
  exit 0
fi
if [[ "$args" == *"NetworkSettings.Networks"* ]]; then printf 'so-recovery-net\n'; exit 0; fi
if [[ "$args" == *"PortBindings"* ]]; then printf 'null\n'; exit 0; fi
if [[ "$args" == *"range .Mounts"* ]]; then printf '%s\n' "${TEST_MOUNTS:-volume:so-recovery-db:/var/lib/postgresql/18/docker}"; exit 0; fi
if [[ "$1" == "container" && "$2" == "inspect" ]] || [[ "$1" == "volume" && "$2" == "inspect" ]]; then exit 0; fi
exit 0
STUB
chmod +x "$BIN"/*
check_recovery(){
  local label="$1" expect="$2" mounts="$3"
  set +e
  ( TEST_MOUNTS="$mounts" backup_validate_recovery_container so-recovery-logical logical-db ) >/dev/null 2>&1
  local rc=$?; set -e
  if { [[ "$expect" == pass && $rc -eq 0 ]] || [[ "$expect" == fail && $rc -ne 0 ]]; }; then
    ok "$label"
  else
    bad "$label rc=$rc"
  fi
}
check_recovery "labelled recovery volume accepted" pass 'volume:so-recovery-db:/var/lib/postgresql/18/docker'
check_recovery "arbitrary unlabelled-named volume rejected" fail 'volume:random-unlabelled-volume:/var/lib/postgresql/18/docker'
check_recovery "live database volume rejected" fail 'volume:school-mgt-database-data:/var/lib/postgresql/18/docker'
check_recovery "bind mount rejected" fail 'bind:/etc:/var/lib/postgresql/18/docker'

# --- D: PITR fails closed while production PostgreSQL is running
APP="$TMP/app"; mkdir -p "$APP/pgbackrest" "$APP/pgbackrest-spool"
printf 'BACKUP_ROOT=%s\nPGBACKREST_STANZA=school\n' "$APP" > "$APP/.env.backup"
chmod 0600 "$APP/.env.backup"
printf 'IMAGE_REF=ghcr.io/example/app@sha256:%064d\n' 0 > "$APP/.env.deploy"
printf 'POSTGRES_USER=postgres\nDB_ADMIN_USERNAME=postgres\nDB_USERNAME=school_app\nINIT_ADMIN_DB_USERNAME=admin_app\n' > "$APP/.env.database"
printf 'DB_USERNAME=school_app\nDB_PASSWORD=x\nADMIN_DB_USERNAME=admin_app\nADMIN_DB_PASSWORD=y\n' > "$APP/.env.runtime"
printf 'BESZEL_HUB_URL=http://100.113.111.23:8090\nBESZEL_AGENT_KEY=ssh-ed25519-test\nBESZEL_AGENT_TOKEN=test\n' > "$APP/.env.monitoring"
printf 'x' > "$APP/.env.backup-secrets"; chmod 0600 "$APP/.env.backup-secrets"
printf '[global]\nrepo1-type=azure\n[school]\npg1-path=/var/lib/postgresql/18/docker\npg1-user=postgres\n' > "$APP/pgbackrest/pgbackrest.conf"

cat > "$BIN/stat" <<'STUB'
#!/usr/bin/env bash
fmt="$2"; path="${@: -1}"
if [[ "$fmt" == "%a" ]]; then
  case "$path" in *.conf) printf '644\n' ;; *) printf '600\n' ;; esac
elif [[ "$path" == *spool* ]]; then printf '70:70\n'
else printf '0:0\n'; fi
STUB
cat > "$BIN/docker" <<'STUB'
#!/usr/bin/env bash
args="$*"
if [[ "$args" == *"State.Status"* ]]; then printf '%s\n' "${PROD_STATUS:-running}"; exit 0; fi
if [[ "$args" == *".Labels"* ]]; then
  case "$args" in
    *"recovery.created-by"*) printf 'backup-dr\n' ;;
    *"recovery.role"*) printf 'pitr\n' ;;
    *) printf 'true\n' ;;
  esac
  exit 0
fi
if [[ "$args" == *"mount-ok"* ]]; then printf 'mount-ok\n'; exit 0; fi
if [[ "$args" == *"id -u; id -g"* ]]; then printf '70\n70\n'; exit 0; fi
if [[ "$args" == *"restore"* ]]; then exit 1; fi
if [[ "$1" == "volume" && "$2" == "inspect" ]]; then exit 0; fi
exit 0
STUB
chmod +x "$BIN"/*
run_pitr(){
  set +e
  PROD_STATUS="$1" APP_DIR="$APP" bash "$HERE/backup-pitr.sh" \
    --target-volume so-recovery-pitr --target-time '2026-11-24T03:00:00Z' \
    --env-file "$APP/.env.backup" > "$TMP/pitr.out" 2>&1
  RC=$?; set -e
}
run_pitr running
[[ $RC -ne 0 && "$(grep -c 'production PostgreSQL is running' "$TMP/pitr.out")" -eq 1 ]] \
  && ok "PITR fails closed when production is running" || bad "same-host PITR not refused"
run_pitr exited
[[ "$(grep -c 'production PostgreSQL is running' "$TMP/pitr.out")" -eq 0 ]] \
  && ok "PITR proceeds when production is not running" || bad "stopped production still blocked"

echo
if [[ $fails -eq 0 ]]; then echo "ALL REVIEW FIX TESTS PASSED"; else echo "FAILURES: $fails"; fi
exit "$fails"
