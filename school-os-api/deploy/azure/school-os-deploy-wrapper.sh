#!/usr/bin/env bash
# Root-owned deployment entry point for the restricted 'deploy' SSH account.
#
# This is the ONLY deployment command GitHub Actions may invoke via sudo.
# It accepts exactly one argument: a fully pinned immutable GHCR image digest.
# It never accepts a script path, Compose file, shell command or extra arguments.
set -Eeuo pipefail

umask 027
export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin

readonly APP_DIR=/opt/school-os
readonly ADMIN_USER=empuci
readonly DEPLOY_SCRIPT="$APP_DIR/deploy.sh"
# The lock is deliberately NOT acquired here. deploy.sh and rollback.sh use the
# single root-controlled /run/school-os-deploy.lock; taking it in the wrapper
# would acquire the same lock twice in one process chain and fail spuriously.
readonly WRAPPER_PATH=/usr/local/sbin/school-os-deploy

die() {
  echo "school-os-deploy: $*" >&2
  exit 1
}

# --- host invariant checks ---------------------------------------------------
# Mode bits alone are not sufficient: POSIX ACLs can grant 'deploy' access even
# when the mode looks restrictive. Fail closed if getfacl is unavailable.
check_no_deploy_acl() {
  local path="$1" label="$2" acl mask="" mask_default="" line perms effective applicable_mask c g
  local -a groups=()

  command -v getfacl >/dev/null 2>&1 \
    || die "getfacl is required for the ACL audit; install the acl package"
  acl="$(getfacl -p "$path" 2>/dev/null)" \
    || die "cannot read ACLs for $label: $path"

  while IFS= read -r line; do
    [[ "$line" == mask::* ]] && mask="${line#mask::}"
    [[ "$line" == default:mask::* ]] && mask_default="${line#default:mask::}"
  done <<< "$acl"

  # Compare literal names/IDs. Never build a regex from group names. id prints
  # space-separated values on one line, so split into arrays explicitly.
  local -a name_groups=() gid_groups=()
  read -r -a name_groups <<< "$(id -nG deploy 2>/dev/null || true)"
  read -r -a gid_groups <<< "$(id -G deploy 2>/dev/null || true)"
  groups=("${name_groups[@]}" "${gid_groups[@]}")

  while IFS= read -r line; do
    perms=""
    if [[ "$line" == user:deploy:* ]]; then
      perms="${line#user:deploy:}"
    elif [[ "$line" == default:user:deploy:* ]]; then
      perms="${line#default:user:deploy:}"
    else
      for g in "${groups[@]}"; do
        if [[ "$line" == "group:$g:"* ]]; then
          perms="${line#group:$g:}"
          break
        fi
        if [[ "$line" == "default:group:$g:"* ]]; then
          perms="${line#default:group:$g:}"
          break
        fi
      done
    fi
    [[ -n "$perms" ]] || continue

    applicable_mask="$mask"
    [[ "$line" == default:* ]] && applicable_mask="$mask_default"
    effective=""
    for c in r w x; do
      if [[ "$perms" == *"$c"* ]] \
         && { [[ -z "$applicable_mask" ]] || [[ "$applicable_mask" == *"$c"* ]]; }; then
        effective+="$c"
      fi
    done
    [[ -z "$effective" ]] \
      || die "$label has an effective ACL grant to deploy ($effective): $path"
  done <<< "$acl"
}

# Reject supplementary-group access outright: even r-x through a group must not
# be available to 'deploy' on any protected path.
check_deploy_not_in_gid() {
  local gid="$1" label="$2" path="$3"
  if id -G deploy 2>/dev/null | tr ' ' '\n' | grep -qx "$gid"; then
    die "$label is owned by a group that includes deploy (GID $gid): $path"
  fi
}

check_root_controlled() {
  local path="$1" label="$2" uid gid mode
  [[ -e "$path" && ! -L "$path" ]] || die "$label is missing or a symlink: $path"
  if [[ ! -f "$path" && ! -d "$path" ]]; then
    die "$label has an unexpected file type: $path"
  fi
  uid="$(stat -c '%u' "$path")" || die "cannot stat $label: $path"
  gid="$(stat -c '%g' "$path")" || die "cannot stat $label: $path"
  mode="$(stat -c '%a' "$path")" || die "cannot stat $label: $path"
  [[ "$uid" == "0" ]] || die "$label is not root-owned: $path"
  # 'other' must never have write access; group rwx is only safe if deploy is
  # not in that group, which is checked unconditionally below.
  (( (8#$mode & 002) == 0 )) || die "$label is world-writable: $path ($mode)"
  check_deploy_not_in_gid "$gid" "$label" "$path"
  check_no_deploy_acl "$path" "$label"
}

check_root_only() {
  local path="$1" label="$2" uid gid mode
  [[ -e "$path" ]] || die "$label is missing: $path"
  [[ ! -L "$path" ]] || die "$label is a symlink: $path"
  if [[ ! -f "$path" && ! -d "$path" ]]; then
    die "$label has an unexpected file type: $path"
  fi
  uid="$(stat -c '%u' "$path")" || die "cannot stat $label: $path"
  gid="$(stat -c '%g' "$path")" || die "cannot stat $label: $path"
  mode="$(stat -c '%a' "$path")" || die "cannot stat $label: $path"
  [[ "$uid" == "0" ]] || die "$label is not root-owned: $path"
  (( (8#$mode & 077) == 0 )) || die "$label is accessible beyond root: $path ($mode)"
  check_deploy_not_in_gid "$gid" "$label" "$path"
  check_no_deploy_acl "$path" "$label"
}

# Enumerate with a regular file so a failed find cannot be hidden by process
# substitution. Every entry is checked; enumeration completeness is verified.
audit_compose_trees() {
  local tree scan_file link_file entry expected_count processed_count=0 link
  command -v find >/dev/null 2>&1 || die "find is required for the compose input audit"
  command -v mktemp >/dev/null 2>&1 || die "mktemp is required for the compose input audit"
  command -v tr >/dev/null 2>&1 || die "tr is required for the compose input audit"
  command -v wc >/dev/null 2>&1 || die "wc is required for the compose input audit"

  for tree in "$APP_DIR/monitoring" "$APP_DIR/postgres-init"; do
    [[ -d "$tree" && ! -L "$tree" ]] \
      || die "required directory is missing or a symlink: $tree"
  done

  scan_file="$(mktemp /run/school-os-scan.XXXXXX)" \
    || die "cannot create compose scan file"
  if ! find -P "$APP_DIR/monitoring" "$APP_DIR/postgres-init" -print0 > "$scan_file" 2>/dev/null; then
    rm -f "$scan_file"
    die "failed to enumerate compose input trees"
  fi
  expected_count="$(tr -cd '\0' < "$scan_file" | wc -c)" \
    || { rm -f "$scan_file"; die "cannot count compose input entries"; }
  [[ "$expected_count" =~ ^[0-9]+$ ]] \
    || { rm -f "$scan_file"; die "invalid compose input count: '$expected_count'"; }
  expected_count=$((10#$expected_count))

  link_file="$(mktemp /run/school-os-links.XXXXXX)" \
    || { rm -f "$scan_file"; die "cannot create symlink scan file"; }
  if ! find -P "$APP_DIR/monitoring" "$APP_DIR/postgres-init" -type l -print -quit > "$link_file" 2>/dev/null; then
    rm -f "$scan_file" "$link_file"
    die "failed to scan compose input trees for symlinks"
  fi
  link="$(cat "$link_file")"
  rm -f "$link_file"
  [[ -z "$link" ]] || { rm -f "$scan_file"; die "symlink in compose input tree: $link"; }

  while IFS= read -r -d '' entry; do
    check_root_controlled "$entry" "compose input"
    processed_count=$((processed_count + 1))
  done < "$scan_file"
  rm -f "$scan_file"

  (( processed_count == expected_count )) \
    || die "incomplete compose input scan: $processed_count of $expected_count entries checked"
}

verify_host_invariants() {
  # Path components of the deployment directory, including / and the runtime
  # directory that holds the shared deployment lock.
  check_root_controlled / "root filesystem"
  check_root_controlled /opt "parent directory"
  check_root_controlled /run "runtime directory"
  check_root_controlled "$APP_DIR" "deployment directory"
  check_root_controlled /usr/local/sbin "wrapper directory"
  check_root_controlled "$WRAPPER_PATH" "deployment wrapper"

  # The deployment script and every file Compose needs.
  local required
  for required in \
    "$DEPLOY_SCRIPT" \
    "$APP_DIR/docker-compose.yml" \
    "$APP_DIR/.env.deploy" \
    "$APP_DIR/.env.database" \
    "$APP_DIR/.env.migration" \
    "$APP_DIR/.env.runtime" \
    "$APP_DIR/.env.monitoring" \
    "$APP_DIR/.env.admin"; do
    check_root_controlled "$required" "required deployment file"
  done
  [[ -x "$DEPLOY_SCRIPT" ]] || die "deployment script is not executable: $DEPLOY_SCRIPT"

  audit_compose_trees

  if [[ -e "$APP_DIR/.env" ]]; then
    check_root_controlled "$APP_DIR/.env" "compose default env file"
  fi

  # Root's Docker configuration is the only GHCR credential store; it must be
  # present, root-owned, regular and root-only. Its contents are never printed.
  check_root_only /root "root home"
  check_root_only /root/.docker "root Docker config directory"
  check_root_only /root/.docker/config.json "root Docker credentials"

  # Docker socket must exist as a real Unix socket, not a symlink or other type.
  [[ -S /var/run/docker.sock && ! -L /var/run/docker.sock ]] \
    || die "/var/run/docker.sock is missing, a symlink, or not a socket"
  local socket_uid socket_gid socket_mode
  socket_uid="$(stat -c '%u' /var/run/docker.sock)" || die "cannot stat Docker socket"
  socket_gid="$(stat -c '%g' /var/run/docker.sock)" || die "cannot stat Docker socket"
  socket_mode="$(stat -c '%a' /var/run/docker.sock)" || die "cannot stat Docker socket"
  [[ "$socket_uid" == "0" ]] || die "Docker socket is not root-owned"
  if id -G deploy 2>/dev/null | tr ' ' '\n' | grep -qx "$socket_gid"; then
    die "deploy can reach the Docker socket via GID $socket_gid"
  fi
  (( (8#$socket_mode & 006) == 0 )) \
    || die "Docker socket is accessible beyond owner/group: $socket_mode"
  check_no_deploy_acl /var/run/docker.sock "Docker socket"

  # No back door through group membership.
  [[ "$(id -u deploy)" != "0" ]] || die "deploy account must not be uid 0"
  local group
  for group in docker root sudo "$ADMIN_USER"; do
    if id -nG deploy 2>/dev/null | grep -qw "$group"; then
      die "deploy account is a member of the privileged/administrator group '$group'"
    fi
  done
}

[[ "$(id -u)" -eq 0 ]] || die "wrapper must run as root"
[[ "$#" -eq 1 ]] || die "usage: school-os-deploy <ghcr.io/elusiee/school-os@sha256:<64 lowercase hex>>"

IMAGE_REF="$1"
[[ "$IMAGE_REF" =~ ^ghcr\.io/elusiee/school-os@sha256:[0-9a-f]{64}$ ]] \
  || die "image reference must be ghcr.io/elusiee/school-os@sha256:<64 lowercase hex>"

verify_host_invariants

# No lock here: deploy.sh owns the single lock for the whole operation.
# Deliberately clear the caller's environment. Docker/GHCR credentials are read
# from root's own Docker config; no credentials are passed through sudo.
exec env -i \
  PATH="$PATH" \
  HOME=/root \
  TERM=dumb \
  APP_DIR="$APP_DIR" \
  IMAGE_REF="$IMAGE_REF" \
  /bin/bash "$DEPLOY_SCRIPT"
