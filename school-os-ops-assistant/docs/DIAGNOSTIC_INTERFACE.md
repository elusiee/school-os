# Diagnostic interface

All endpoints are `GET` only on `ops-diagnostics`, require header `X-Ops-Token`, return bounded JSON and have fixed query parameters. Unknown parameters are ignored or clamped to safe defaults. There are no write endpoints.

| Tool / endpoint | Query arguments | Output | Notes |
|---|---|---|---|
| `server_status` `/v1/server/status` | none | Uptime, load, memory, CPU note, Docker disk usage | Host filesystem usage is explicitly reported unavailable. |
| `disk_status` `/v1/disk/status` | none | Docker disk usage only | Not a host filesystem measurement. |
| `memory_status` `/v1/memory/status` | none | Total/free/available, swap totals and usage | Reads fixed `/proc/meminfo`. |
| `cpu_status` `/v1/cpu/status` | none | Logical CPUs, usage percentage between samples, sample time | First sample has `usage_percent: null`. |
| `container_status` `/v1/containers/status` | optional `name` from `OPS_CONTAINER_ALLOWLIST` | Names, state, status, restart counts | Via filtered proxy only. |
| `container_metrics` `/v1/containers/metrics` | optional `name` from allowlist | One CPU/memory/network sample per allowed container | `stream=false`. |
| `backend_logs` `/v1/backend/logs` | `lines` (≤500), `window`, `severity`, `keyword`, `request_id`, `context` (≤5) | Bounded redacted entries + repeated patterns | Primary application observability source. |
| `backend_log_search` | same endpoint, `keyword` required | Same shape, fewer lines | Literal substring, bounded. |
| `backend_health` `/v1/backend/health` | none | Status or explicit unavailable reason | Requires `OPS_BACKEND_HEALTH_URL`; unset by default. |
| `nginx_status` `/v1/nginx/status` | none | Status or explicit unavailable reason | Requires `OPS_NGINX_STATUS_URL`; unset by default. |
| `network_checks` `/v1/network/checks` | `target` must be a key in `OPS_NETWORK_TARGETS` | Reachable true/false | TCP connect only, fixed timeout. |
| `tailscale_status` `/v1/tailscale/status` | none | Interface up flag, operstate, `peer_list_available: false` | No CLI execution. |

## Host-level script rules

This project uses no host-level shell script. `ops-diagnostics` is a fixed Go binary that:

- reads only hardcoded file names under fixed mount points;
- accepts no executable name, shell command, arbitrary path, container ID from a user or arbitrary host from a user;
- returns bounded output;
- has no write capability.

## Unavailable sources

When a source is missing or not authorized, endpoints return `{"available": false, "source": "...", "reason": "..."}` (or an equivalent explicit `unavailable` field). The assistant must report this to the user rather than guessing. Currently unavailable by default: backend actuator health, nginx status, host filesystem usage, Tailscale peer list.
