# Configuration reference

Copy `.env.example` to a local `.env`, fill values, keep it out of Git. The same `OPS_DIAGNOSTICS_TOKEN` must exist in both processes.

## Required

| Variable | Description |
|---|---|
| `OPS_ALLOWED_NUMBERS` | Comma-separated authorized numbers/JIDs. Startup fails if empty. |
| `OPS_DIAGNOSTICS_TOKEN` | Shared token, ≥16 chars, for assistant→diagnostics calls. |
| `OPS_DIAGNOSTICS_URL` | Internal URL, default `http://ops-diagnostics:8081`. |
| `OPS_LLM_BASE_URL` | OpenAI-compatible Chat Completions base URL. |
| `OPS_LLM_API_KEY` | Hosted API key. |
| `OPS_LLM_MODEL` | Model ID chosen by you. |

## Optional — assistant

| Variable | Default | Meaning |
|---|---|---|
| `OPS_ALLOWED_GROUPS` | empty | Group IDs allowed in addition to sender allowlist. |
| `OPS_RATE_PER_MINUTE` / `OPS_RATE_PER_HOUR` | 8 / 40 | Per-sender limits. |
| `OPS_MAX_CONCURRENT` | 2 | Global concurrency cap. |
| `OPS_MAX_INPUT_CHARS` | 2000 | Message bound. |
| `OPS_STATE_DIR` | `./state` | WhatsApp session DB location. |
| `OPS_PAIRING_QR_PATH` | `<state>/pairing-qr.txt` | QR payload file (0600). |
| `OPS_DIAGNOSTICS_TIMEOUT` | 15s | Per-diagnostic-call timeout. |
| `OPS_LLM_TIMEOUT` | 30s | LLM HTTP timeout. |
| `OPS_LLM_MAX_OUTPUT_TOKENS` | 800 | Output cap. |
| `OPS_LLM_TEMPERATURE` | 0.2 | Determinism knob. |
| `OPS_MAX_CONTEXT_BYTES` | 48000 | Evidence cap for prompt. |
| `OPS_MAX_ANSWER_CHARS` | 3500 | WhatsApp reply cap. |
| `OPS_CAPTURE_*` | see `.env.example` | Capture directory, retention, count, size. |
| `OPS_REDACT_*` | true | Email/phone redaction flags and extra patterns. |
| `OPS_CONTAINER_ALLOWLIST` | four repo container names | Containers that may be inspected. |
| `OPS_NETWORK_TARGETS` | empty | `id=host:port` allowlist for TCP checks. |

## Optional — diagnostics only

| Variable | Default | Meaning |
|---|---|---|
| `OPS_DIAG_LISTEN` | `127.0.0.1:8081` | Internal listen address. The Docker Compose service overrides this to `0.0.0.0:8081` so the assistant can reach it over the private container network; no host port is published. |
| `OPS_LOG_DIR` | `/var/log/school-os` | Mounted logs subpath target. Must be absolute. |
| `OPS_MAX_LOG_LINES` / `OPS_MAX_LOG_BYTES` | 500 / 65536 | Log output caps. |
| `OPS_MAX_LOG_WINDOW` | 24h | Maximum requested time window. |
| `OPS_MAX_SEARCH_RESULTS` | 100 | Match cap. |
| `OPS_HOST_PROC_DIR` / `OPS_HOST_SYS_DIR` | `/host/proc` / `/host/sys` | Fixed read-only mounts. |
| `OPS_DIAG_REQUEST_TIMEOUT` | 5s | Docker proxy and optional URL probe timeout. |
| `OPS_DOCKER_PROXY_URL` | `http://ops-socket-proxy:2375` | Filtered proxy on private network. |
| `OPS_TAILSCALE_IFACE` | `tailscale0` | Interface name from repo deployment scripts. |
| `OPS_BACKEND_HEALTH_URL` | empty | Explicit opt-in; otherwise health is "unavailable". |
| `OPS_NGINX_STATUS_URL` | empty | Explicit opt-in; otherwise nginx is "unavailable". |

## Safety rules

- Invalid regexes, invalid URLs, empty allowlist, short token or out-of-range limits cause startup failure.
- Environment values are never echoed to logs or diagnostics responses.
- Defaults favor least privilege and smallest output.
