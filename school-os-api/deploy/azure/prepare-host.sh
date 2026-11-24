#!/usr/bin/env bash
# Azure staging Docker host preparation.
# Run as root after azure-host-setup.sh has installed the restricted wrapper.
# This script only prepares Docker resources and environment files; it never
# starts School OS application containers.
set -Eeuo pipefail

die() {
  echo "prepare-host.sh: $*" >&2
  exit 2
}

assert_dir_or_absent() {
  local path="$1" label="$2"
  if [[ -L "$path" ]]; then die "$label is a symlink: $path"; fi
  if [[ -e "$path" ]] && [[ ! -d "$path" ]]; then
    die "$label exists but is not a directory: $path"
  fi
}

# Early preflight: full-tree symlink audit before any install/chown/chmod or
# file creation. find -P does not follow symlinks; a failed scan fails closed.
preflight_directory_tree() {
  local component first_link
  command -v find >/dev/null 2>&1 || die "find is required for the symlink preflight audit"

  if [[ -L "$APP_DIR" ]]; then die "application directory is a symlink: $APP_DIR"; fi
  if [[ -e "$APP_DIR" && ! -d "$APP_DIR" ]]; then
    die "application directory exists but is not a directory: $APP_DIR"
  fi

  for component in \
    "$APP_DIR/monitoring" \
    "$APP_DIR/monitoring/grafana" \
    "$APP_DIR/monitoring/grafana/provisioning" \
    "$APP_DIR/monitoring/grafana/dashboards" \
    "$APP_DIR/postgres-init" \
    "$APP_DIR/backups"; do
    if [[ -L "$component" ]]; then die "directory component is a symlink: $component"; fi
    if [[ -e "$component" && ! -d "$component" ]]; then
      die "directory component exists but is not a directory: $component"
    fi
  done

  if [[ -d "$APP_DIR" ]]; then
    first_link="$(find -P "$APP_DIR" -type l -print -quit 2>/dev/null)" \
      || die "symlink preflight scan failed for $APP_DIR"
    [[ -z "$first_link" ]] || die "symlink found in application tree: $first_link"
  fi
}

[[ "$(id -u)" -eq 0 ]] || die "prepare-host.sh must run as root"

command -v docker >/dev/null 2>&1 || die "Docker Engine is required"
docker compose version >/dev/null 2>&1 || die "Docker Compose plugin is required"

APP_DIR="${APP_DIR:-/opt/school-os}"
ADMIN_GROUP="${ADMIN_GROUP:-empuci}"
DEPLOY_USER="${DEPLOY_USER:-deploy}"

# Account validation before any changes.
id -u "$DEPLOY_USER" >/dev/null 2>&1 || die "'$DEPLOY_USER' account does not exist"
id -u "$ADMIN_GROUP" >/dev/null 2>&1 || die "administrator account '$ADMIN_GROUP' does not exist"
getent group "$ADMIN_GROUP" >/dev/null 2>&1 || die "administrator group '$ADMIN_GROUP' does not exist"
id -nG "$ADMIN_GROUP" 2>/dev/null | grep -qw "$ADMIN_GROUP" \
  || die "'$ADMIN_GROUP' is not a member of group '$ADMIN_GROUP'"
if id -nG "$DEPLOY_USER" 2>/dev/null | grep -qw "$ADMIN_GROUP"; then
  die "'$DEPLOY_USER' must not be a member of administrator group '$ADMIN_GROUP'"
fi
for group in docker sudo root; do
  if id -nG "$DEPLOY_USER" 2>/dev/null | grep -qw "$group"; then
    die "'$DEPLOY_USER' must not be a member of group '$group'"
  fi
done

# No filesystem modification may occur before this audit completes.
preflight_directory_tree

[[ "$(uname -m)" == "aarch64" ]] || die "ARM64 Azure host required"
grep -q 'Ubuntu' /etc/os-release || die "Ubuntu host required"
docker info >/dev/null 2>&1 || die "Docker daemon is not ready"

# Check the database volume BEFORE creating directories, networks, volumes or
# environment files. An existing database is never treated as automatically
# safe; ALLOW_EXISTING_DATABASE_VOLUME=1 is only explicit administrator review.
database_volume_exists=0
if docker volume inspect school-mgt-database-data >/dev/null 2>&1; then
  database_volume_exists=1
fi
if [[ "$database_volume_exists" -eq 1 ]] \
   && [[ "${ALLOW_EXISTING_DATABASE_VOLUME:-0}" != "1" ]]; then
  echo "Database volume school-mgt-database-data already exists." >&2
  echo "Back it up and assess roles/migrations first; an existing database is NOT automatically safe." >&2
  echo "Re-run with ALLOW_EXISTING_DATABASE_VOLUME=1 only after that review." >&2
  exit 4
fi

# Compose configuration directories must exist and be real directories.
for dir in "$APP_DIR" "$APP_DIR/backups" \
           "$APP_DIR/monitoring" \
           "$APP_DIR/monitoring/grafana" \
           "$APP_DIR/monitoring/grafana/provisioning" \
           "$APP_DIR/monitoring/grafana/dashboards" \
           "$APP_DIR/postgres-init"; do
  [[ -d "$dir" && ! -L "$dir" ]] \
    || die "required Compose configuration directory is missing or a symlink: $dir"
done

install -d -o root -g "$ADMIN_GROUP" -m 2750 "$APP_DIR" \
  || die "cannot create $APP_DIR"
install -d -o root -g "$ADMIN_GROUP" -m 2750 "$APP_DIR/backups" \
  "$APP_DIR/monitoring/grafana/provisioning" "$APP_DIR/monitoring/grafana/dashboards" \
  || die "cannot create deployment directories"
# The official postgres entrypoint reads /docker-entrypoint-initdb.d as the
# container's 'postgres' user, so this directory must stay world-traversable.
install -d -o root -g "$ADMIN_GROUP" -m 0755 "$APP_DIR/postgres-init" \
  || die "cannot create $APP_DIR/postgres-init"

# Network and six external volumes are created idempotently; nothing is deleted.
docker network inspect school-mgt-network >/dev/null 2>&1 \
  || docker network create school-mgt-network >/dev/null \
  || die "cannot create Docker network school-mgt-network"

for volume in school-mgt-database-data school-mgt-backend-data school-mgt-redis-data \
              school-mgt-clamav-data school-mgt-prometheus-data school-mgt-grafana-data; do
  if ! docker volume inspect "$volume" >/dev/null 2>&1; then
    docker volume create "$volume" >/dev/null || die "cannot create Docker volume $volume"
  fi
done

# Environment files are data. Existing content is preserved.
for file in .env.database .env.migration .env.runtime .env.deploy .env.monitoring .env.admin; do
  environment_file="$APP_DIR/$file"
  if [[ -L "$environment_file" ]]; then
    die "refusing to change ownership/mode of a symlink: $environment_file"
  fi
  if [ ! -e "$environment_file" ]; then
    : > "$environment_file" || die "cannot create $environment_file"
    echo "Created empty $environment_file; populate it before deployment."
  fi
  [[ -f "$environment_file" ]] || die "not a regular file: $environment_file"
  chown root:"$ADMIN_GROUP" "$environment_file" || die "cannot chown $environment_file"
  chmod 0660 "$environment_file" || die "cannot chmod $environment_file"
done

if docker ps -a --filter name='^school-mgt-database$' --format '{{.Names}}' \
   | grep -qx school-mgt-database; then
  echo "Existing database container detected; review backups before changing initialization." >&2
fi

echo "Host preparation checks completed for $APP_DIR."
