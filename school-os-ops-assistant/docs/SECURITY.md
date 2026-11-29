# Security architecture

## Docker API exposure — exact endpoints

The AI-facing assistant has **no Docker API access at all**. The diagnostics service can reach only a filtered proxy over a private internal Docker network. The proxy holds the sole `docker.sock` mount and is configured as follows in `docker-compose.yml`:

### Allowed (read-only, GET only)

| Endpoint | Why it is necessary | Requester |
|---|---|---|
| `GET /_ping` | Proxy/daemon readiness; no data. | diagnostics |
| `GET /containers/json` | Container names, state, status; the basis for all container checks. | diagnostics |
| `GET /containers/{id}/json` | Restart counts and health state (`RestartCount` is not reliably in the list response). IDs are taken only from `/containers/json` and validated as 64 lowercase hex characters. | diagnostics |
| `GET /containers/{id}/stats?stream=false` | One bounded CPU/memory/network sample; streaming is explicitly disabled. | diagnostics |
| `GET /system/df` | Docker disk usage of images/containers/volumes/build cache. Gracefully reported unavailable if the proxy does not permit it. | diagnostics |

### Denied

`POST` and every other HTTP method (`POST: 0`); logs (`ALLOW_LOGS: 0`); exec (`EXEC: 0`); start/stop/restart/pause/unpause; image, network, volume, secret, config, build, commit, auth, session, swarm, service, task, node, plugin and distribution routes; events, top and archive.

Application logs are **not** obtained from the Docker log API. They are read from the `school-mgt-backend-data` volume.

### Why a read-only socket mount is insufficient

A `:ro` bind of `/var/run/docker.sock` only prevents writing to the socket file itself. The Docker Engine API available over that socket still permits `POST /containers/create`, `POST /containers/{id}/start`, `POST /exec`, and host filesystem mounts. Therefore the socket is mounted **only** in the filtered third-party proxy, never in `ops-assistant` or `ops-diagnostics`. The proxy image is pinned by the immutable digest already used in this repository.

### Network separation

- `ops-data`: assistant ↔ diagnostics. Normal bridge because the assistant needs outbound HTTPS for WhatsApp and the LLM. No ports are published to the host.
- `ops-docker`: diagnostics ↔ proxy. `internal: true`. The assistant is not attached, so it has no route to the proxy.
- The proxy publishes no host ports.

## WhatsApp authorization

- `OPS_ALLOWED_NUMBERS` is mandatory and checked on **every** inbound message before diagnostics, capture or LLM work.
- Numbers are normalized to digits; a JID such as `1555@s.whatsapp.net` is accepted only if its digits match an allowlisted entry.
- Group messages are denied unless both the group and the sender are explicitly allowlisted.
- Unauthorized messages produce no reply and no diagnostic activity. Logging records only a generic "denied message" line, never the sender number.
- The WhatsApp JID is the strongest identity available to an unofficial client, but it is not cryptographic proof of the person holding the phone. Treat the allowlist as an access control, not as authentication of a human identity.

## Tool and argument restrictions

- Tool names come from a closed enum. Unknown tools are rejected.
- Every argument is validated independently of the LLM: integer ranges, enums, bounded strings, strict character sets, request-ID format. Unknown arguments are rejected.
- No tool accepts a shell command, executable name, file path, container ID supplied by a user, or network host supplied by a user.
- Container IDs used in Docker API paths come only from the Docker list response and are regex-validated.
- Network targets must be predefined operator config keys.
- At most four tools per message; duplicate plans are de-duplicated.

## Log privacy

- Only the `logs` subpath of the backend data volume is mounted, read-only. No env files, database data, assets, support attachments or archives of other data are mounted.
- Redaction runs in the diagnostics service before logs leave it, again after dispatcher collection and finally on the outgoing WhatsApp message.
- Patterns cover JWTs, Authorization/Bearer, cookies, password/secret/token/API-key fields, database connection credentials, private-key blocks, card-like numbers, emails and phone numbers. Extra operator regexes are supported.
- Output is bounded by lines, bytes, time window, matches and context size. Entire log files are never forwarded.

## Prohibited by construction

No shell or exec endpoint; no arbitrary file read; no write endpoint on any HTTP service; no container mutation; no infrastructure changes; no install; no SSH key access; no database record access; no autonomous remediation; no unsolicited messages; no LLM-driven tool execution.

## Residual risks

- Unofficial WhatsApp integration can be blocked or the number banned; see [WHATSAPP_SETUP.md](WHATSAPP_SETUP.md).
- Redaction is heuristic and may miss novel secret formats; never assume it is perfect.
- Sending redacted excerpts to a hosted LLM is a third-party data transfer; review your provider's data-processing terms.
- Host `/proc` and `/sys` are mounted read-only; they expose host metadata to the diagnostics container, which is why that container has no LLM and no WhatsApp.
