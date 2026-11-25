#!/usr/bin/env bash
# Azure staging host preparation for School OS.
#
# Run as root ONLY once on the VM, from the copied Azure deploy directory.
# This script creates the restricted deploy account, installs the root-owned
# deployment wrapper and sudoers rule, and fixes ownership/permissions.
# It does NOT create Docker credentials, configure GitHub secrets, or deploy.
#
# Re-run safety: existing SSH configuration, SSH keys, the deploy account home,
# environment files, backups, monitoring content and deployment state files are
# never deleted or overwritten. Root-owned deployment scripts, the wrapper and
# the sudoers rule are refreshed on every run; monitoring files are installed
# only when missing, then their ownership/mode is normalised.
set -Eeuo pipefail

export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin

readonly APP_DIR=/opt/school-os
readonly ADMIN_USER=empuci
readonly DEPLOY_USER=deploy
readonly WRAPPER_SRC=school-os-deploy-wrapper.sh
readonly WRAPPER_DST=/usr/local/sbin/school-os-deploy
readonly SUDOERS_SRC=sudoers-deploy
readonly SUDOERS_DST=/etc/sudoers.d/99-school-os-deploy
readonly PG_INIT_SCRIPTS=("postgres-init/00-create-databases.sh" "postgres-init/10-provision-roles.sh")

die() {
  echo "azure-host-setup: $*" >&2
  exit 1
}

# Never follow a symlink while changing ownership/modes. These helpers reject
# anything that is not the real, expected object before chown/chmod/install run.
assert_regular_file() {
  local path="$1" label="$2"
  if [[ -L "$path" ]]; then die "$label is a symlink: $path"; fi
  [[ -f "$path" ]] || die "$label is not a regular file: $path"
}

assert_dir_or_absent() {
  local path="$1" label="$2"
  if [[ -L "$path" ]]; then die "$label is a symlink: $path"; fi
  if [[ -e "$path" ]] && [[ ! -d "$path" ]]; then
    die "$label exists but is not a directory: $path"
  fi
}

reject_symlinks_under() {
  local root="$1" label="$2" link
  [[ -d "$root" ]] || return 0
  while IFS= read -r -d '' link; do
    die "$label contains a symlink: $link"
  done < <(find "$root" -type l -print0)
}

# Early preflight: audit the existing tree for symlinks BEFORE any filesystem
# modification under APP_DIR (and before account/group changes). find -P never
# follows symlinks; -print -quit stops at the first one and preserves find's
# exit status so a failed scan fails closed.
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

# Validate the sudoers source BEFORE installing it. The temporary file is
# removed on every failure path, so a failed validation cannot leave a
# partially installed sudoers configuration behind.
validate_sudoers_source() {
  local tmp
  command -v visudo >/dev/null 2>&1 || die "visudo is required to validate sudoers-deploy"
  assert_regular_file "$SUDOERS_SRC" "sudoers source"
  tmp="$(mktemp /etc/sudoers.d/.school-os-validate.XXXXXX)" \
    || die "cannot create a sudoers validation file"
  if ! install -o root -g root -m 0440 "$SUDOERS_SRC" "$tmp"; then
    rm -f "$tmp"
    die "cannot stage sudoers source for validation"
  fi
  if ! visudo -cf "$tmp" >/dev/null; then
    rm -f "$tmp"
    die "sudoers-deploy failed visudo validation; nothing was installed"
  fi
  rm -f "$tmp"
}

# Report pre-existing sudo grants for the deploy account. Nothing is removed;
# unexpected grants require explicit administrator acknowledgement.
audit_existing_sudoers() {
  local source_file matches unexpected=0
  for source_file in /etc/sudoers /etc/sudoers.d/*; do
    [[ -f "$source_file" ]] || continue
    [[ "$source_file" == "$SUDOERS_DST" ]] && continue
    matches="$(grep -nEi 'deploy' "$source_file" 2>/dev/null \
      | grep -vEi '^[0-9]+:[[:space:]]*#|^[0-9]+:[[:space:]]*$' || true)"
    if [[ -n "$matches" ]]; then
      echo "AUDIT: existing sudoers rule(s) affecting '$DEPLOY_USER' in $source_file:" >&2
      echo "$matches" >&2
      unexpected=1
    fi
  done
  if [[ "$unexpected" -eq 1 ]]; then
    echo "AUDIT: no privileges were removed. A human administrator must review the grants above." >&2
    if [[ "${ACKNOWLEDGE_EXISTING_DEPLOY_SUDOERS:-0}" != "1" ]]; then
      die "unexpected sudoers grants require review; re-run with ACKNOWLEDGE_EXISTING_DEPLOY_SUDOERS=1 after that review"
    fi
    echo "AUDIT: administrator acknowledgement recorded (ACKNOWLEDGE_EXISTING_DEPLOY_SUDOERS=1)." >&2
  else
    echo "AUDIT: no pre-existing sudoers grants found for '$DEPLOY_USER'." >&2
  fi
}

# ---------------------------------------------------------------------------
# Preflight validation. Everything below must succeed before account,
# permission, or filesystem changes are made.
# ---------------------------------------------------------------------------
[[ "$(id -u)" -eq 0 ]] || die "run this script as root"

for tool in find getfacl install mktemp sort awk sed head; do
  command -v "$tool" >/dev/null 2>&1 || die "required tool is missing: $tool"
done
command -v bash >/dev/null 2>&1 || die "bash is required"
command -v sudo >/dev/null 2>&1 || die "sudo is required"
command -v visudo >/dev/null 2>&1 || die "visudo is required"
command -v docker >/dev/null 2>&1 || die "Docker Engine is required"
docker compose version >/dev/null 2>&1 || die "Docker Compose plugin is required"

# Full-tree symlink audit must precede every write below.
preflight_directory_tree

[[ "$(uname -m)" == "aarch64" ]] || die "Azure staging host must be ARM64"
grep -q 'Ubuntu 24.04' /etc/os-release || die "expected Ubuntu Server 24.04 LTS"

# sudoers-deploy uses an anchored POSIX ERE for command arguments, which needs
# sudo >= 1.9.10. Fail closed rather than installing a rule that silently
# degrades to glob matching (or is rejected) on an older sudo.
sudo_version="$(sudo -V 2>/dev/null | sed -n 's/^Sudo version \([0-9][0-9.]*\).*/\1/p' | head -n 1 || true)"
[[ -n "$sudo_version" ]] || die "unable to determine the installed sudo version"
sudo_regex_supported="$(printf '%s\n' "$sudo_version" | awk -F. '
  { if ($1 > 1 || ($1 == 1 && $2 > 9) || ($1 == 1 && $2 == 9 && $3 >= 10)) print "yes"; else print "no" }
')"
[[ "$sudo_regex_supported" == "yes" ]] \
  || die "sudo $sudo_version is too old for sudoers-deploy; sudo >= 1.9.10 is required"

# Administrator account and group must both exist, and the administrator must
# actually be a member of the intended group before we assign ownership.
id -u "$ADMIN_USER" >/dev/null 2>&1 || die "human administrator '$ADMIN_USER' must exist"
getent group "$ADMIN_USER" >/dev/null 2>&1 || die "administrator group '$ADMIN_USER' must exist"
id -nG "$ADMIN_USER" 2>/dev/null | grep -qw "$ADMIN_USER" \
  || die "'$ADMIN_USER' is not a member of group '$ADMIN_USER'"

# Validate every required source file and directory before any changes.
required_sources=(
  "$WRAPPER_SRC" "$SUDOERS_SRC" docker-compose.yml .env.admin.example
  deploy.sh rollback.sh prepare-host.sh
  monitoring/prometheus.yml
  monitoring/grafana/provisioning/dashboards/dashboards.yml
  monitoring/grafana/provisioning/datasources/prometheus.yml
  monitoring/grafana/dashboards/school-management-overview.json
  "${PG_INIT_SCRIPTS[@]}"
)
for source_file in "${required_sources[@]}"; do
  assert_regular_file "$source_file" "required source file"
done
for source_dir in monitoring monitoring/grafana monitoring/grafana/provisioning \
                  monitoring/grafana/provisioning/dashboards \
                  monitoring/grafana/provisioning/datasources \
                  monitoring/grafana/dashboards postgres-init; do
  [[ -d "$source_dir" && ! -L "$source_dir" ]] \
    || die "required source directory is missing or a symlink: $source_dir"
done
for script in "$WRAPPER_SRC" deploy.sh rollback.sh prepare-host.sh \
              "${PG_INIT_SCRIPTS[@]}"; do
  bash -n "$script" || die "shell syntax validation failed for $script"
done
validate_sudoers_source

# ---------------------------------------------------------------------------
# Account setup. Existing accounts, homes, SSH keys and /etc/ssh are untouched.
# ---------------------------------------------------------------------------
if ! id -u "$DEPLOY_USER" >/dev/null 2>&1; then
  useradd --system --home-dir /home/deploy --shell /bin/bash --user-group "$DEPLOY_USER" \
    || die "could not create '$DEPLOY_USER'"
fi

# The deployment account must never have Docker socket access or general sudo.
for group in docker sudo root "$ADMIN_USER"; do
  if id -nG "$DEPLOY_USER" 2>/dev/null | grep -qw "$group"; then
    deluser "$DEPLOY_USER" "$group" >/dev/null \
      || die "could not remove '$DEPLOY_USER' from group '$group'"
    echo "Removed '$DEPLOY_USER' from group '$group'"
  fi
done

audit_existing_sudoers

# ---------------------------------------------------------------------------
# Filesystem installation.
# ---------------------------------------------------------------------------
assert_dir_or_absent "$APP_DIR" "deployment directory"
for dir in "$APP_DIR/backups" \
           "$APP_DIR/monitoring" \
           "$APP_DIR/monitoring/grafana" \
           "$APP_DIR/monitoring/grafana/provisioning" \
           "$APP_DIR/monitoring/grafana/dashboards" \
           "$APP_DIR/postgres-init"; do
  assert_dir_or_absent "$dir" "deployment subdirectory"
done
install -d -o root -g "$ADMIN_USER" -m 2750 "$APP_DIR" \
  || die "cannot create $APP_DIR"
install -d -o root -g "$ADMIN_USER" -m 2750 \
  "$APP_DIR/backups" \
  "$APP_DIR/monitoring/grafana/provisioning" \
  "$APP_DIR/monitoring/grafana/dashboards" \
  || die "cannot create deployment subdirectories"

# Privileged shell scripts: root-owned, executable by root and the human admin.
for file in deploy.sh rollback.sh prepare-host.sh; do
  if [[ -L "$APP_DIR/$file" ]]; then die "install destination is a symlink: $APP_DIR/$file"; fi
  install -o root -g "$ADMIN_USER" -m 0750 "$file" "$APP_DIR/$file" \
    || die "cannot install $file"
done
# Non-executable data files remain 0640 root:$ADMIN_USER.
for file in docker-compose.yml .env.admin.example; do
  if [[ -L "$APP_DIR/$file" ]]; then die "install destination is a symlink: $APP_DIR/$file"; fi
  install -o root -g "$ADMIN_USER" -m 0640 "$file" "$APP_DIR/$file" \
    || die "cannot install $file"
done

# Both required PostgreSQL initialization scripts must be installed.
assert_dir_or_absent "$APP_DIR/postgres-init" "postgres init directory"
install -d -o root -g "$ADMIN_USER" -m 0755 "$APP_DIR/postgres-init" \
  || die "cannot create $APP_DIR/postgres-init"
for source_file in "${PG_INIT_SCRIPTS[@]}"; do
  destination="$APP_DIR/postgres-init/$(basename "$source_file")"
  if [[ -L "$destination" ]]; then die "install destination is a symlink: $destination"; fi
  install -o root -g "$ADMIN_USER" -m 0644 "$source_file" "$destination" \
    || die "cannot install required postgres init script $source_file"
done

# Monitoring configuration: install only missing files so administrator edits
# survive a re-run. Ownership/modes are normalised; content is never overwritten.
install_monitoring_file() {
  local src="$1" dst="$2"
  [[ -f "$src" ]] || die "missing monitoring source: $src"
  assert_regular_file "$src" "monitoring source"
  if [[ -L "$dst" ]]; then die "monitoring destination is a symlink: $dst"; fi
  if [[ -e "$dst" ]]; then
    assert_regular_file "$dst" "existing monitoring file"
    echo "PRESERVE: keeping existing $dst" >&2
  else
    install -o root -g "$ADMIN_USER" -m 0640 "$src" "$dst" \
      || die "cannot install monitoring file $src"
    echo "INSTALL: created $dst" >&2
  fi
}

install_monitoring_file monitoring/prometheus.yml "$APP_DIR/monitoring/prometheus.yml"
while IFS= read -r -d '' src; do
  relative="${src#monitoring/grafana/}"
  destination="$APP_DIR/monitoring/grafana/$relative"
  parent_dir="$(dirname "$destination")"
  assert_dir_or_absent "$parent_dir" "monitoring directory"
  install -d -o root -g "$ADMIN_USER" -m 2750 "$parent_dir" \
    || die "cannot create monitoring directory $parent_dir"
  install_monitoring_file "$src" "$destination"
done < <(find monitoring/grafana -type f -print0)

find "$APP_DIR/monitoring" -type d -exec chown root:"$ADMIN_USER" {} + \
  -exec chmod 2750 {} + || die "cannot normalise monitoring directories"
find "$APP_DIR/monitoring" -type f -exec chown root:"$ADMIN_USER" {} + \
  -exec chmod 0640 {} + || die "cannot normalise monitoring files"

# Environment files are data, never shell code. Existing content is preserved.
for file in .env.database .env.migration .env.runtime .env.deploy .env.monitoring .env.admin; do
  environment_file="$APP_DIR/$file"
  if [[ -L "$environment_file" ]]; then
    die "refusing to change ownership/mode of a symlink: $environment_file"
  fi
  if [[ ! -e "$environment_file" ]]; then
    : > "$environment_file" || die "cannot create $environment_file"
  fi
  assert_regular_file "$environment_file" "environment file"
  chown root:"$ADMIN_USER" "$environment_file" || die "cannot chown $environment_file"
  chmod 0660 "$environment_file" || die "cannot chmod $environment_file"
done

reject_symlinks_under "$APP_DIR" "deployment directory"

# The deploy account must not share ANY group that administers /opt/school-os.
admin_groups=("$ADMIN_USER" docker sudo root)
if [[ -d "$APP_DIR" ]]; then
  while IFS= read -r group_name; do
    [[ -n "$group_name" ]] && admin_groups+=("$group_name")
  done < <(find "$APP_DIR" -printf '%g\n' 2>/dev/null | sort -u)
fi
deploy_primary_group="$(id -gn "$DEPLOY_USER" 2>/dev/null || true)"
for group_name in "${admin_groups[@]}"; do
  [[ "$group_name" == "$deploy_primary_group" ]] && continue
  if id -nG "$DEPLOY_USER" 2>/dev/null | grep -qw "$group_name"; then
    deluser "$DEPLOY_USER" "$group_name" >/dev/null 2>&1 \
      || die "could not remove '$DEPLOY_USER' from administrator group '$group_name'"
    echo "Removed '$DEPLOY_USER' from administrator group '$group_name'"
  fi
done

# Root wrapper and sudoers file: install atomically. The sudoers source was
# already validated with visudo before any account/filesystem change.
if [[ -L "$WRAPPER_DST" || -L "$SUDOERS_DST" ]]; then
  die "refusing to overwrite a symlinked deployment destination"
fi
install -o root -g root -m 0750 "$WRAPPER_SRC" "$WRAPPER_DST" \
  || die "cannot install the deployment wrapper"
sudo_tmp="$(mktemp /etc/sudoers.d/.99-school-os-deploy.XXXXXX)" \
  || die "cannot stage the sudoers file"
if ! install -o root -g root -m 0440 "$SUDOERS_SRC" "$sudo_tmp"; then
  rm -f "$sudo_tmp"; die "cannot stage the sudoers file"
fi
if ! visudo -cf "$sudo_tmp" >/dev/null; then
  rm -f "$sudo_tmp"; die "staged sudoers file failed visudo validation"
fi
if ! mv -f "$sudo_tmp" "$SUDOERS_DST"; then
  rm -f "$sudo_tmp"; die "cannot install the validated sudoers file"
fi
visudo -cf "$SUDOERS_DST" >/dev/null || die "installed sudoers file failed visudo validation"

echo "Azure host preparation complete."
echo "Next steps (as '$ADMIN_USER' or root):"
echo "  1. Populate deployment .env.* files with real values; keep them root:$ADMIN_USER 0660."
echo "     The backup layer is NOT installed here; install it separately as documented"
echo "     in BACKUP_AND_DR.md. Its .env.backup and .env.backup-secrets are root:root 0600."
echo "  2. Confirm root already has private GHCR pull credentials; do not add a deploy login."
echo "  3. Run $APP_DIR/prepare-host.sh as root to create Docker volumes/network."
echo "  4. Review the sudoers audit output above; any unexpected grant requires administrator sign-off."
echo "  5. GitHub Actions may only invoke: sudo -n $WRAPPER_DST <pinned-image-ref>."
echo "Existing monitoring files were preserved; new ones were installed from this bundle."
