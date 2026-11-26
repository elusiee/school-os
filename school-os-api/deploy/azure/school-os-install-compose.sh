#!/usr/bin/env bash
# Root-only installer for the CI-rendered, digest-pinned Azure deployment bundle.
#
# Installed by azure-host-setup.sh as /usr/local/sbin/school-os-install-compose.
# The restricted 'deploy' account may invoke it via one narrowly scoped sudo
# rule with exactly one argument: the lowercase SHA-256 of the staged bundle.
# It never accepts a path, a shell command, an image reference or extra args.
set -Eeuo pipefail

umask 027
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin

readonly APP_DIR=/opt/school-os
readonly ADMIN_GROUP=empuci
readonly SPOOL_DIR="/home/deploy/.school-os-compose"

die() {
  echo "school-os-install-compose: $*" >&2
  exit 1
}

[[ "$(id -u)" -eq 0 ]] || die "installer must run as root"
[[ "$#" -eq 1 ]] || die "usage: school-os-install-compose <64 lowercase hex sha256>"
expected="$1"
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] \
  || die "argument must be 64 lowercase hexadecimal characters"

for tool in sha256sum grep awk sort stat find mktemp install mv rm tar; do
  command -v "$tool" >/dev/null 2>&1 || die "$tool is required"
done

# The spool is owned by 'deploy' and is the only location CI can write to.
[[ -d "$SPOOL_DIR" && ! -L "$SPOOL_DIR" ]] || die "spool directory is missing or a symlink: $SPOOL_DIR"
spool_uid="$(stat -c '%u' "$SPOOL_DIR")" || die "cannot stat $SPOOL_DIR"
[[ "$spool_uid" == "$(id -u deploy)" ]] || die "spool directory is not owned by deploy"
spool_mode="$(stat -c '%a' "$SPOOL_DIR")" || die "cannot stat $SPOOL_DIR"
(( (8#$spool_mode & 077) == 0 )) || die "spool directory is accessible beyond deploy: $spool_mode"

link="$(find -P "$SPOOL_DIR" -maxdepth 1 -type l -print -quit 2>/dev/null)" \
  || die "cannot scan the spool directory"
[[ -z "$link" ]] || die "symlink in spool directory: $link"

staged="$SPOOL_DIR/${expected}.tar.gz"
[[ -f "$staged" && ! -L "$staged" ]] || die "staged bundle is missing or not a regular file"

actual="$(sha256sum "$staged" | awk '{print $1}')" || die "cannot checksum staged bundle"
[[ "$actual" == "$expected" ]] || die "checksum mismatch: expected $expected, got $actual"

work="$(mktemp -d /run/school-os-bundle.XXXXXX)" || die "cannot create extraction directory"
trap 'rm -rf "$work"' EXIT

# Reject links/devices/FIFOs and absolute or traversing member names before
# extraction. Only the fixed allowlist below is ever installed.
if tar -tvzf "$staged" | grep -Ev '^[-d]'; then
  die "bundle contains an unexpected entry type"
fi
tar -xzf "$staged" -C "$work" || die "cannot extract the staged bundle"

expected_members="$(cat <<'EOF'
deploy.sh
docker-compose.yml
manifest.sha256
postgres-init/00-create-databases.sh
postgres-init/10-provision-roles.sh
postgres-init/admin-database.sql.tmpl
postgres-init/migration-role.sql.tmpl
postgres-init/runtime-role.sql.tmpl
EOF
)"
actual_members="$(cd "$work" && find . -type f -printf '%P\n' | sort)" \
  || die "cannot enumerate the extracted bundle"
[[ "$actual_members" == "$expected_members" ]] \
  || die "unexpected bundle members: $actual_members"

expected_manifest="$(cat <<'EOF'
deploy.sh
docker-compose.yml
postgres-init/00-create-databases.sh
postgres-init/10-provision-roles.sh
postgres-init/admin-database.sql.tmpl
postgres-init/migration-role.sql.tmpl
postgres-init/runtime-role.sql.tmpl
EOF
)"
manifest_paths="$(awk '{print $2}' "$work/manifest.sha256" | sort)" \
  || die "cannot read bundle manifest"
[[ "$manifest_paths" == "$expected_manifest" ]] \
  || die "unexpected manifest entries: $manifest_paths"
(cd "$work" && sha256sum -c --status manifest.sha256) \
  || die "bundle manifest checksum verification failed"

compose="$work/docker-compose.yml"
if grep -Eq '\$\{(POSTGRES|CLAMAV)_IMAGE_REF:\?' "$compose"; then
  die "rendered Compose file contains unresolved image placeholders"
fi
grep -Eq '^[[:space:]]*image:[[:space:]]*ghcr\.io/[^[:space:]]+/school-os-postgres@sha256:[0-9a-f]{64}[[:space:]]*$' "$compose" \
  || die "rendered Compose file has no pinned PostgreSQL digest"
grep -Eq '^[[:space:]]*image:[[:space:]]*ghcr\.io/[^[:space:]]+/school-os-clamav@sha256:[0-9a-f]{64}[[:space:]]*$' "$compose" \
  || die "rendered Compose file has no pinned ClamAV digest"
for template in admin-database.sql.tmpl migration-role.sql.tmpl runtime-role.sql.tmpl; do
  [[ -f "$work/postgres-init/$template" && ! -L "$work/postgres-init/$template" ]] \
    || die "postgres template is missing: $template"
done

[[ -d "$APP_DIR" && ! -L "$APP_DIR" ]] || die "deployment directory is missing or a symlink"
[[ -d "$APP_DIR/postgres-init" && ! -L "$APP_DIR/postgres-init" ]] \
  || die "postgres-init directory is missing or a symlink"

# Prepare every replacement in a temporary file first; only then move them
# into place, so a later failure cannot leave a half-updated deployment.
declare -a temps=() targets=()
prepare_install() {
  local source="$1" target="$2" mode="$3" tmp dir
  [[ -f "$source" && ! -L "$source" ]] || die "bundle file is not a regular file: $source"
  dir="$(dirname "$target")"
  [[ -d "$dir" && ! -L "$dir" ]] || die "install directory is missing or a symlink: $dir"
  if [[ -e "$target" || -L "$target" ]]; then
    [[ -f "$target" && ! -L "$target" ]] || die "install target is not a regular file: $target"
  fi
  tmp="$(mktemp "$dir/.$(basename "$target").tmp.XXXXXX")" \
    || die "cannot create temporary file for $target"
  temps+=("$tmp")
  targets+=("$target")
  install -o root -g "$ADMIN_GROUP" -m "$mode" "$source" "$tmp" \
    || die "cannot stage $target"
}

prepare_install "$compose" "$APP_DIR/docker-compose.yml" 0640
prepare_install "$work/deploy.sh" "$APP_DIR/deploy.sh" 0750
prepare_install "$work/postgres-init/00-create-databases.sh" \
  "$APP_DIR/postgres-init/00-create-databases.sh" 0644
prepare_install "$work/postgres-init/10-provision-roles.sh" \
  "$APP_DIR/postgres-init/10-provision-roles.sh" 0644
prepare_install "$work/postgres-init/admin-database.sql.tmpl" \
  "$APP_DIR/postgres-init/admin-database.sql.tmpl" 0644
prepare_install "$work/postgres-init/migration-role.sql.tmpl" \
  "$APP_DIR/postgres-init/migration-role.sql.tmpl" 0644
prepare_install "$work/postgres-init/runtime-role.sql.tmpl" \
  "$APP_DIR/postgres-init/runtime-role.sql.tmpl" 0644

for index in "${!temps[@]}"; do
  mv -f "${temps[$index]}" "${targets[$index]}" \
    || die "cannot atomically replace ${targets[$index]}"
done

rm -f "$staged" || die "installed bundle but could not clear the spool"

echo "Installed digest-pinned deployment bundle $expected"
