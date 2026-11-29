#!/usr/bin/env bash
#
# School OS Ops Assistant - staging deployment helper
#
# This script ONLY manages the independent school-os-ops-assistant Compose
# project. It never modifies school-os-api/deploy/*, existing containers,
# volumes, networks, GitHub Actions, Cloudflare Pages or server configuration.
# It never deletes the WhatsApp state volume and never uses `down -v`.
#
# Usage:
#   ./deploy.sh init-env          # create .env from .env.example (once)
#   ./deploy.sh preflight         # read-only checks; changes nothing
#   ./deploy.sh deploy            # build + pull pinned proxy + up -d + verify
#   ./deploy.sh verify            # container status + safe log tail
#   ./deploy.sh logs              # tail assistant logs
#   ./deploy.sh pairing-status    # report whether QR file exists (no content)
#   ./deploy.sh pairing-qr        # copy QR payload to a local 0600 file
#   ./deploy.sh restart           # restart assistant only (state preserved)
#   ./deploy.sh stop              # stop this project only (state preserved)
#
# The QR payload is a pairing credential. The pairing-qr command writes it to
# a local 0600 file; scan it locally and delete the file immediately.

set -Eeuo pipefail

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_FILE="$PROJECT_DIR/docker-compose.yml"
ENV_FILE="$PROJECT_DIR/.env"
EXAMPLE_FILE="$PROJECT_DIR/.env.example"

EXTERNAL_VOLUME="school-mgt-backend-data"
ASSISTANT_CONTAINER="school-os-ops-assistant"
DIAGNOSTICS_CONTAINER="school-os-ops-diagnostics"
PROXY_CONTAINER="school-os-ops-socket-proxy"
BACKEND_CONTAINER="school-mgt-backend"
QR_LOCAL="${OPS_QR_OUTPUT:-$PROJECT_DIR/pairing-qr.txt}"

log()  { printf '[deploy] %s\n' "$*"; }
warn() { printf '[deploy][WARN] %s\n' "$*" >&2; }
die()  { printf '[deploy][ERROR] %s\n' "$*" >&2; exit 1; }

need_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "required command not found: $1"
}

compose() {
  docker compose -f "$COMPOSE_FILE" "$@"
}

# Reads a value without ever printing it.
env_value() {
  awk -F= -v key="$1" '$1 == key { print substr($0, index($0, "=") + 1); exit }' "$ENV_FILE"
}

require_env_value() {
  local key="$1"
  [[ -n "$(env_value "$key")" ]] || die "$key is required in $ENV_FILE"
}

init_env() {
  [[ ! -e "$ENV_FILE" ]] || die "$ENV_FILE already exists; refusing to overwrite it"
  [[ -f "$EXAMPLE_FILE" ]] || die "missing $EXAMPLE_FILE"
  cp "$EXAMPLE_FILE" "$ENV_FILE"
  chmod 600 "$ENV_FILE"
  log "created $ENV_FILE (mode 0600). Edit it before running deploy."
  log "Set OPS_ALLOWED_NUMBERS, OPS_DIAGNOSTICS_TOKEN, OPS_LLM_* and verify paths."
}

preflight() {
  need_cmd docker
  docker compose version >/dev/null 2>&1 || die "Docker Compose v2 is required"

  [[ -f "$COMPOSE_FILE" ]] || die "missing $COMPOSE_FILE"
  [[ -f "$ENV_FILE" ]] || die "missing $ENV_FILE; run './deploy.sh init-env' and edit it first"

  chmod 600 "$ENV_FILE"

  require_env_value OPS_ALLOWED_NUMBERS
  require_env_value OPS_DIAGNOSTICS_TOKEN
  require_env_value OPS_DIAGNOSTICS_URL
  require_env_value OPS_LLM_BASE_URL
  require_env_value OPS_LLM_API_KEY
  require_env_value OPS_LLM_MODEL
  require_env_value OPS_STATE_DIR
  require_env_value OPS_PAIRING_QR_PATH
  require_env_value OPS_CAPTURE_DIR

  [[ "$(env_value OPS_LLM_API_KEY)" != "REPLACE_WITH_LLM_API_KEY" ]] || die "replace the placeholder OPS_LLM_API_KEY"
  [[ "$(env_value OPS_DIAGNOSTICS_TOKEN)" != "REPLACE_WITH_A_RANDOM_32_CHAR_TOKEN" ]] || die "replace the placeholder OPS_DIAGNOSTICS_TOKEN"

  local token
  token="$(env_value OPS_DIAGNOSTICS_TOKEN)"
  (( ${#token} >= 16 )) || die "OPS_DIAGNOSTICS_TOKEN must be at least 16 characters"

  local base_url
  base_url="$(env_value OPS_LLM_BASE_URL)"
  case "$base_url" in
    *api.groq.com*)
      [[ "$base_url" == "https://api.groq.com/openai/v1" ]] ||
        die "Groq requires OPS_LLM_BASE_URL=https://api.groq.com/openai/v1"
      ;;
  esac

  if [[ "$(env_value OPS_ALLOWED_NUMBERS)" == "15550102030" ]]; then
    warn "example OPS_ALLOWED_NUMBERS value detected; verify it is your real number"
  fi

  docker volume inspect "$EXTERNAL_VOLUME" >/dev/null 2>&1 ||
    die "external volume '$EXTERNAL_VOLUME' not found; do not create it from this script"

  docker ps \
    --filter "name=^/${BACKEND_CONTAINER}\$" \
    --filter "status=running" \
    --format '{{.Names}}' | grep -qx "$BACKEND_CONTAINER" ||
    die "School OS backend container '$BACKEND_CONTAINER' is not running"

  log "preflight OK (existing School OS containers/volumes untouched)"
}

deploy() {
  preflight

  log "building ops-assistant and ops-diagnostics images"
  compose build ops-diagnostics ops-assistant

  log "pulling pinned filtered Docker socket proxy image"
  compose pull ops-socket-proxy

  log "starting this project only"
  compose up -d

  verify
}

verify() {
  need_cmd docker
  compose ps

  local state
  state="$(docker inspect -f '{{.State.Status}}' "$ASSISTANT_CONTAINER" 2>/dev/null || true)"
  [[ "$state" == "running" ]] || die "assistant container is not running (state=$state)"

  state="$(docker inspect -f '{{.State.Status}}' "$DIAGNOSTICS_CONTAINER" 2>/dev/null || true)"
  [[ "$state" == "running" ]] || die "diagnostics container is not running (state=$state)"

  state="$(docker inspect -f '{{.State.Status}}' "$PROXY_CONTAINER" 2>/dev/null || true)"
  [[ "$state" == "running" ]] || die "socket proxy container is not running (state=$state)"

  logs
  if docker logs --tail=200 "$ASSISTANT_CONTAINER" 2>&1 | grep -Fq 'llm request failed'; then
    warn "recent LLM failure detected; check the logged status/category/provider_error"
  fi
  log "verify complete"
}

logs() {
  need_cmd docker
  log "--- $ASSISTANT_CONTAINER (last 50 lines) ---"
  docker logs --tail=50 "$ASSISTANT_CONTAINER" 2>&1 || true
  log "--- $DIAGNOSTICS_CONTAINER (last 20 lines) ---"
  docker logs --tail=20 "$DIAGNOSTICS_CONTAINER" 2>&1 || true
}

pairing_status() {
  need_cmd docker
  if docker cp "$ASSISTANT_CONTAINER:/app/state/pairing-qr.txt" - >/dev/null 2>&1; then
    log "QR file is present in the assistant state volume"
  else
    log "QR file is absent (already paired, or pairing has not started)"
  fi
}

pairing_qr() {
  need_cmd docker
  [[ ! -e "$QR_LOCAL" ]] || die "refusing to overwrite $QR_LOCAL; move or delete it first"
  umask 077
  docker cp "$ASSISTANT_CONTAINER:/app/state/pairing-qr.txt" "$QR_LOCAL" ||
    die "QR file not found in container; the assistant may already be paired"
  chmod 600 "$QR_LOCAL"
  log "QR payload written to $QR_LOCAL (mode 0600)"
  log "This is a pairing credential: scan locally, then delete the file."
}

restart() {
  preflight
  compose restart ops-assistant
  verify
}

stop() {
  need_cmd docker
  compose stop
  log "stopped this project only; state volumes were preserved"
}

usage() {
  cat <<'EOF'
This script ONLY manages the independent school-os-ops-assistant Compose
project. It never modifies school-os-api/deploy/*, existing containers,
volumes, networks, GitHub Actions, Cloudflare Pages or server configuration.
It never deletes the WhatsApp state volume and never uses `down -v`.

Usage:
  ./deploy.sh init-env          # create .env from .env.example (once)
  ./deploy.sh preflight         # read-only checks; changes nothing
  ./deploy.sh deploy            # build + pull pinned proxy + up -d + verify
  ./deploy.sh verify            # container status + safe log tail
  ./deploy.sh logs              # tail assistant logs
  ./deploy.sh pairing-status    # report whether QR file exists (no content)
  ./deploy.sh pairing-qr        # copy QR payload to a local 0600 file
  ./deploy.sh restart           # restart assistant only (state preserved)
  ./deploy.sh stop              # stop this project only (state preserved)

The QR payload is a pairing credential. The pairing-qr command writes it to
a local 0600 file; scan it locally and delete the file immediately.
EOF
}

case "${1:-help}" in
  init-env)        init_env ;;
  preflight)       preflight ;;
  deploy)          deploy ;;
  verify)          verify ;;
  logs)            logs ;;
  pairing-status)  pairing_status ;;
  pairing-qr)      pairing_qr ;;
  restart)         restart ;;
  stop)            stop ;;
  help|-h|--help)  usage ;;
  *)               die "unknown command: $1 (use './deploy.sh help')" ;;
esac
