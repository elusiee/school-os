#!/usr/bin/env bash
# Extract the pgBackRest binary and its shared libraries from the pinned image
# into a root-controlled host directory so PostgreSQL's archive_command can
# invoke it. This prepares files locally; it does not deploy or start anything.
set -Eeuo pipefail

AZURE_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=backup-lib.sh
source "$AZURE_DIR/backup-lib.sh"

APP_DIR="${APP_DIR:-/opt/school-os}"
BACKUP_ENV="$APP_DIR/.env.backup"
BACKUP_ROOT="$(backup_require_env "$BACKUP_ENV" BACKUP_ROOT 'backup config')"
BIN_DIR="$BACKUP_ROOT/pgbackrest-bin"
IMAGE='woblerr/pgbackrest:2.60.1@sha256:3c403d2d866a4cce60d6defed0cd8296bd15012aae3f3c2f463bef5f48be0f14'
TMP_CONTAINER="school-os-pgbackrest-extract-$$"

backup_require_root
backup_require_commands docker grep awk tr cp mkdir rm chmod chown

cleanup() {
  docker rm -f "$TMP_CONTAINER" >/dev/null 2>&1 || true
}
trap cleanup EXIT

docker create --name "$TMP_CONTAINER" --entrypoint /bin/sh "$IMAGE" -c 'sleep infinity' >/dev/null \
  || backup_die "cannot create extraction container from pinned image"
docker start "$TMP_CONTAINER" >/dev/null || backup_die "cannot start extraction container"
pgbin="$(docker exec "$TMP_CONTAINER" sh -c 'command -v pgbackrest' 2>/dev/null | tr -d '\r\n')"
[[ -n "$pgbin" ]] || backup_die "pgbackrest binary not found in pinned image"

mkdir -p "$BIN_DIR" || backup_die "cannot create $BIN_DIR"
# The PostgreSQL archive process runs as UID/GID 70. Directories must be
# traversable and the binary readable/executable by 70; root keeps ownership
# so UID 70 cannot replace the binary.
chmod 0755 "$BIN_DIR" || backup_die "cannot chmod $BIN_DIR"
chown root:root "$BIN_DIR" || backup_die "cannot chown $BIN_DIR"

docker cp "$TMP_CONTAINER:$pgbin" "$BIN_DIR/pgbackrest" >/dev/null \
  || backup_die "cannot copy pgbackrest binary"
chmod 0755 "$BIN_DIR/pgbackrest" || backup_die "cannot chmod extracted binary"
chown root:root "$BIN_DIR/pgbackrest" || backup_die "cannot chown extracted binary"

# Copy every dynamic dependency referenced by ldd into a matching lib tree.
while IFS= read -r line; do
  lib=""
  case "$line" in
    *" => /"*) lib="${line#* => }"; lib="${lib%% *}" ;;
    "/"*) lib="${line%% *}" ;;
    *) continue ;;
  esac
  [[ -f "$lib" ]] || continue
  target="$BIN_DIR/lib/$(basename "$lib")"
  mkdir -p "$(dirname "$target")" || backup_die "cannot create lib directory"
  chmod 0755 "$(dirname "$target")" || backup_die "cannot chmod lib directory"
  chown root:root "$(dirname "$target")" || backup_die "cannot chown lib directory"
  docker cp "$TMP_CONTAINER:$lib" "$target" >/dev/null \
    || backup_die "cannot copy shared library $lib"
  chmod 0755 "$target" || backup_die "cannot chmod shared library $lib"
  chown root:root "$target" || backup_die "cannot chown shared library $lib"
done < <(docker exec "$TMP_CONTAINER" sh -c "ldd '$pgbin' 2>/dev/null || true")

[[ -x "$BIN_DIR/pgbackrest" ]] || backup_die "extracted pgbackrest is not executable"
backup_log "pgBackRest binary and libraries extracted to $BIN_DIR (image $IMAGE)"
