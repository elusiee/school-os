#!/usr/bin/env bash
# Root-only installer for the CI-rendered, digest-pinned Azure Compose file.
#
# Installed by azure-host-setup.sh as /usr/local/sbin/school-os-install-compose.
# The restricted 'deploy' account may invoke it via one narrowly scoped sudo
# rule with exactly one argument: the lowercase SHA-256 of the staged file.
# It never accepts a path, a Compose file, an image reference or extra args.
set -Eeuo pipefail

umask 027
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin

readonly APP_DIR=/opt/school-os
readonly ADMIN_GROUP=empuci
readonly SPOOL_DIR="/home/deploy/.school-os-compose"
readonly COMPOSE_FILE="$APP_DIR/docker-compose.yml"

die() {
  echo "school-os-install-compose: $*" >&2
  exit 1
}

[[ "$(id -u)" -eq 0 ]] || die "installer must run as root"
[[ "$#" -eq 1 ]] || die "usage: school-os-install-compose <64 lowercase hex sha256>"
expected="$1"
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] \
  || die "argument must be 64 lowercase hexadecimal characters"

command -v sha256sum >/dev/null 2>&1 || die "sha256sum is required"
command -v grep >/dev/null 2>&1 || die "grep is required"

# The spool is owned by 'deploy' and is the only location CI can write to.
[[ -d "$SPOOL_DIR" && ! -L "$SPOOL_DIR" ]] || die "spool directory is missing or a symlink: $SPOOL_DIR"
spool_uid="$(stat -c '%u' "$SPOOL_DIR")" || die "cannot stat $SPOOL_DIR"
[[ "$spool_uid" == "$(id -u deploy)" ]] || die "spool directory is not owned by deploy"
spool_mode="$(stat -c '%a' "$SPOOL_DIR")" || die "cannot stat $SPOOL_DIR"
(( (8#$spool_mode & 077) == 0 )) || die "spool directory is accessible beyond deploy: $spool_mode"

# A symlink in the spool must never be followed or installed.
link="$(find -P "$SPOOL_DIR" -maxdepth 1 -type l -print -quit 2>/dev/null)" \
  || die "cannot scan the spool directory"
[[ -z "$link" ]] || die "symlink in spool directory: $link"

staged="$SPOOL_DIR/${expected}.yml"
[[ -f "$staged" && ! -L "$staged" ]] || die "staged Compose file is missing or not a regular file"

actual="$(sha256sum "$staged" | awk '{print $1}')" || die "cannot checksum staged Compose file"
[[ "$actual" == "$expected" ]] || die "checksum mismatch: expected $expected, got $actual"

# Reject unresolved interpolation. CI renders both custom image digests; a
# check here prevents a stale or hand-edited file from replacing the live one.
if grep -Eq '\$\{(POSTGRES|CLAMAV)_IMAGE_REF:\?' "$staged"; then
  die "staged Compose file contains unresolved image placeholders"
fi
grep -Eq '^[[:space:]]*image:[[:space:]]*ghcr\.io/[^[:space:]]+/school-os-postgres@sha256:[0-9a-f]{64}[[:space:]]*$' "$staged" \
  || die "staged Compose file has no pinned PostgreSQL digest"
grep -Eq '^[[:space:]]*image:[[:space:]]*ghcr\.io/[^[:space:]]+/school-os-clamav@sha256:[0-9a-f]{64}[[:space:]]*$' "$staged" \
  || die "staged Compose file has no pinned ClamAV digest"

[[ -d "$APP_DIR" && ! -L "$APP_DIR" ]] || die "deployment directory is missing or a symlink"
if [[ -e "$COMPOSE_FILE" || -L "$COMPOSE_FILE" ]]; then
  [[ -f "$COMPOSE_FILE" && ! -L "$COMPOSE_FILE" ]] || die "live Compose file is not a regular file"
fi

# Atomic replacement with the exact ownership and mode required by the wrapper.
tmp="$(mktemp "$APP_DIR/.docker-compose.yml.tmp.XXXXXX")" \
  || die "cannot create temporary file in $APP_DIR"
trap 'rm -f "$tmp"' EXIT

install -o root -g "$ADMIN_GROUP" -m 0640 "$staged" "$tmp" \
  || die "cannot stage the validated Compose file"
mv -f "$tmp" "$COMPOSE_FILE" \
  || die "cannot atomically replace $COMPOSE_FILE"
trap - EXIT

rm -f "$staged" || die "installed Compose file but could not clear the spool"

echo "Installed digest-pinned Compose file $expected"
