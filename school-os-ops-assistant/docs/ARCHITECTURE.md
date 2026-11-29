# Architecture

## Components

| Component | Responsibility | Privileges |
|---|---|---|
| `ops-assistant` | WhatsApp transport, allowlist, rate limits, intent classification, deterministic dispatch, redaction, LLM explanation, capture writing | No Docker socket, no host mounts, no School OS secrets. Outbound HTTPS only. |
| `ops-diagnostics` | Fixed read-only HTTP endpoints for host and container diagnostics and redacted log excerpts | Read-only backend log subpath; read-only `/proc` and `/sys`; no socket; no LLM; no WhatsApp. |
| `ops-socket-proxy` | Third-party filtered Docker API proxy (pinned digest copied from the repository's existing proxy pattern) | The **only** component with `docker.sock` mounted; GET-only; private internal network; no published port. |

## Message flow

1. WhatsApp text arrives through `whatsmeow` as an `events.Message`. Only the sender JID, chat JID and text are forwarded.
2. `auth.Allowlist` checks the normalized sender before anything else. Group messages require an explicit group + sender allowlist; otherwise they are dropped silently.
3. `ratelimit.Limiter` applies per-sender minute/hour limits. A global semaphore bounds concurrent work.
4. `sanitize.Clean` bounds and normalizes untrusted text.
5. `intent.Classify` deterministically selects at most four allowlisted tools. **The LLM does not choose tools.**
6. `dispatcher.Dispatcher` validates every argument against a closed schema and calls only fixed endpoints on `ops-diagnostics`. Each call has its own timeout and bounded response.
7. `ops-diagnostics` reads fixed files or calls the filtered Docker proxy. Log excerpts are redacted at source before leaving the diagnostics container.
8. Evidence is redacted again in the assistant, then sent with the question in **one** hosted LLM call.
9. The reply is formatted with a deterministic "Sources used / Unavailable" footer, redacted again, bounded to WhatsApp length and sent only to the originating chat.
10. If investigation was requested, a bounded, redacted JSON capture is written locally.

## Why three processes

Combining the LLM-facing process with Docker socket access would make any bug in WhatsApp parsing, prompt handling or LLM output into a host-level compromise. Process and network separation ensure:

- `ops-assistant` has **no route** to `ops-socket-proxy` (different Docker networks).
- `ops-diagnostics` has no WhatsApp session, no LLM key and no unrestricted network path.
- The socket proxy has no application logic, no outbound access and no mutating Docker operations.

A read-only `docker.sock` bind is **not** a permission boundary: the Docker API can still start containers or mount the host filesystem over HTTP. The proxy's GET-only allowlist is the actual control.

## Data sources

Confirmed from repository files (no server inspection was performed):

| Source | Mechanism |
|---|---|
| Application logs | Volume `school-mgt-backend-data`, subpath `logs/`: `school-os-api.jsonl` (primary), `school-os-api.log` (fallback), bounded archived `.gz` files. |
| Host metrics | Fixed read-only `/proc/stat`, `/proc/meminfo`, `/proc/uptime`, `/proc/loadavg`, `/proc/net/dev`, `/sys/class/net/<iface>/flags`, `operstate`. |
| Containers | Filtered Docker API: `/containers/json`, `/containers/{id}/json`, `/containers/{id}/stats`, `/system/df`. |
| Backend health | **Optional only.** `OPS_BACKEND_HEALTH_URL` must be explicitly set by the operator. Unset → reported unavailable. No backend security config, network or port changes are made. |
| Nginx | No nginx configuration exists in this repository. Optional `OPS_NGINX_STATUS_URL` only; otherwise unavailable. |
| Network checks | Only `id=host:port` pairs in operator config `OPS_NETWORK_TARGETS`; TCP connect with timeout. |
| Tailscale | Interface state only from fixed sysfs files; no peer list, no CLI execution. |

## Design decisions

- Go single static binaries, no local model, no database beyond the WhatsApp session store (`modernc.org/sqlite`, pure Go), no background polling.
- One LLM call per user message; no retry storms.
- Deterministic intent classification instead of LLM function-calling: a smaller attack surface and predictable cost.
- Mock WhatsApp transport behind an interface so tests never touch a real account.
- Captures are written only by application code, never by the LLM.
