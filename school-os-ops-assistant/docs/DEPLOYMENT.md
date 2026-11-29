# Deployment guide

**Scope:** this project is independent of the School OS backend, frontend and existing deployments. It must never modify `school-os-api/deploy/*`, existing containers, existing volumes, `.github/workflows/*`, Cloudflare Pages or server configuration.

**Status:** this document is an operator runbook. No deployment has been performed from the development environment. Execute these steps only after explicit approval on the target VM.

---

## 1. What will be deployed

A separate Compose project named `school-os-ops-assistant` with three containers:

| Container | Role | Privileges |
|---|---|---|
| `school-os-ops-assistant` | WhatsApp interface, allowlist, dispatcher, hosted-LLM client, captures | No Docker socket, no host mounts, no published ports, read-only rootfs, dropped capabilities |
| `school-os-ops-diagnostics` | Restricted read-only diagnostic HTTP API | Read-only `logs` subpath of the existing backend volume; read-only `/proc` and `/sys`; no socket |
| `school-os-ops-socket-proxy` | Filtered Docker API proxy, pinned by digest | Only component with `docker.sock` mounted read-only; GET-only; internal network only |

The project creates its own private networks (`ops-data`, `ops-docker`) and its own named volumes (`assistant-state`, `assistant-captures`). It **does not** attach to or modify the existing `school-mgt-network`.

---

## 2. Preconditions

Confirm these before running the script:

1. Docker Engine with Compose v2: `docker compose version`.
2. ARM64 host, because the Compose file pins `TARGETARCH: arm64`. Check with `uname -m`.
3. Existing School OS containers are running, especially `school-mgt-backend`.
4. External volume `school-mgt-backend-data` exists. **Do not create it from this project.** It must already contain `logs/school-os-api.jsonl`.
5. Compose supports `volume.subpath: logs`. If it does not, follow the reviewed fallback in `LOGS_AND_REDACTION.md` — mount the whole volume read-only and keep the code-level path allowlist. Never grant write access.
6. Outbound HTTPS from the host to `web.whatsapp.com` (version refresh and WhatsApp) and to the chosen LLM provider.
7. A private `.env` file with real values. Never commit it.
8. Sufficient free RAM for the conservative budget in `RESOURCE_USAGE.md`.

---

## 3. Transfer and extract

From the approved staging VM, as the deploy user:

```bash
# Example path from prior staging notes; adjust to your actual location.
sudo mkdir -p /home/deploy/school-os-ops-assistant
sudo chown deploy:deploy /home/deploy/school-os-ops-assistant

# Copy the ZIP from your local machine, then:
cd /home/deploy/school-os-ops-assistant
unzip school-os-ops-assistant.zip

cd school-os-ops-assistant
chmod +x deploy.sh
```

The archive contains a top-level `school-os-ops-assistant/` directory, so extraction creates that directory. Do not extract over the existing School OS source tree.

---

## 4. Configure `.env`

Create and edit the private environment file:

```bash
./deploy.sh init-env
nano .env       # or any editor; file is created with mode 0600
```

Required values:

| Variable | Notes |
|---|---|
| `OPS_ALLOWED_NUMBERS` | Comma-separated WhatsApp numbers in digits. Only these senders may query the assistant. |
| `OPS_ALLOWED_GROUPS` | Optional. Group messages are denied unless both group and sender are allowlisted. |
| `OPS_DIAGNOSTICS_TOKEN` | Random string, at least 16 characters. Shared by assistant and diagnostics through the same `.env`. |
| `OPS_DIAGNOSTICS_URL` | Internal URL, normally `http://ops-diagnostics:8081`. |
| `OPS_LLM_BASE_URL` | For Groq this **must** be `https://api.groq.com/openai/v1`. The client appends `/chat/completions`. |
| `OPS_LLM_API_KEY` | Real Groq key. Never print or paste it into logs or chat. |
| `OPS_LLM_MODEL` | A currently supported Groq model ID. Verify from Groq's current model list. |
| `OPS_STATE_DIR` | Keep `/app/state`. WhatsApp session and QR file live in the private `assistant-state` volume. |
| `OPS_PAIRING_QR_PATH` | Keep `/app/state/pairing-qr.txt`. |
| `OPS_CAPTURE_DIR` | Keep `/app/captures`. Captures stay in the private `assistant-captures` volume. |
| `OPS_BACKEND_HEALTH_URL` / `OPS_NGINX_STATUS_URL` | Leave empty unless an explicitly authorized source exists. Do not change backend security config or publish management ports. |

The script refuses placeholder API key/token values and rejects a Groq base URL that is missing `/openai/v1`.

---

## 5. Preflight (read-only)

```bash
./deploy.sh preflight
```

This checks:

- Docker Compose v2 is available.
- `.env` exists and has required values.
- Placeholder key/token values have been replaced.
- Diagnostics token is long enough.
- Groq base URL has the correct path.
- External volume `school-mgt-backend-data` exists.
- `school-mgt-backend` is running.

It changes nothing. Do not continue if it fails.

---

## 6. Deploy

```bash
./deploy.sh deploy
```

This performs:

```bash
docker compose build ops-diagnostics ops-assistant
docker compose pull ops-socket-proxy
docker compose up -d
```

Then it runs verification automatically.

**Never** use `docker compose down -v`. The script never does.

---

## 7. Verify

```bash
./deploy.sh verify
```

Expected:

- `school-os-ops-assistant`, `school-os-ops-diagnostics` and `school-os-ops-socket-proxy` are all running.
- Recent assistant logs include `whatsapp: web version refreshed` and `assistant starting; waiting for WhatsApp connection`.
- If the LLM provider rejected the request, logs now show `llm request failed: status=<code> category=<category> provider_error="<type>"`. This is safe to share for diagnosis.

Manual checks if needed:

```bash
docker compose ps
docker stats --no-stream school-os-ops-assistant school-os-ops-diagnostics school-os-ops-socket-proxy
./deploy.sh logs
```

---

## 8. Pair WhatsApp

```bash
./deploy.sh pairing-status
```

If the QR file is present:

```bash
./deploy.sh pairing-qr
```

This writes the QR payload to a local `0600` file. The payload is a pairing credential:

1. Render/scan it locally.
2. On the phone: WhatsApp → Settings → Linked Devices → Link a Device.
3. Delete the local QR file immediately after pairing.

Do not send the QR payload over chat or store it in a shared location. Pairing instructions and account risks are documented in `WHATSAPP_SETUP.md`.

---

## 9. Functional smoke test

Send `ping` from an allowlisted WhatsApp number. It is intentionally treated as an operational health/status request and should collect `server_status` and `container_status`.

Then check:

```bash
./deploy.sh logs
```

Useful markers:

```text
incoming message received
message accepted by authorization
intent classified: tools=2 capture=false selected=[server_status,container_status]
tool execution started: tool=server_status
tool execution completed: tool=server_status ...
prompt constructed: bytes=... fallback=false truncated=false
llm request started
llm request completed: chars=... elapsed=...
reply delivered
```

If the LLM fails, the log includes the HTTP status and a safe provider error type. See `LLM_SETUP.md` for Groq-specific interpretation.

---

## 10. Configuration changes after deployment

Edit `.env` on the server, then restart only the assistant:

```bash
./deploy.sh restart
```

The WhatsApp session, captures and all state volumes are preserved.

---

## 11. Upgrade procedure

1. Transfer the new ZIP.
2. Extract into the same project directory. **Do not overwrite `.env`.**
3. Re-run:

```bash
chmod +x deploy.sh
./deploy.sh preflight
./deploy.sh deploy
```

State volumes remain intact. No re-pairing is normally required.

---

## 12. Stopping and rollback

Pause the assistant without deleting anything:

```bash
./deploy.sh stop
```

Full removal of this project only, if explicitly approved:

```bash
docker compose down
```

This removes containers and project networks but **not** volumes. Never append `-v`. The external `school-mgt-backend-data` volume must never be removed.

To roll back code, restore the previous project source/ZIP and run `./deploy.sh deploy` again. WhatsApp state is stored in `assistant-state` and is preserved.

---

## 13. Troubleshooting

| Symptom | Likely cause | Action |
|---|---|---|
| `status=401` / `category=auth` | Invalid or inactive Groq key | Replace `OPS_LLM_API_KEY`, then `./deploy.sh restart` |
| `status=404` / `category=not_found` | Wrong base URL path or invalid model ID | Confirm `OPS_LLM_BASE_URL=https://api.groq.com/openai/v1` and a current model ID |
| `status=413` / `category=context_limit` | Provider token/rate limit | Lower `OPS_MAX_CONTEXT_BYTES` or use a higher-tier model; do not retry automatically |
| `status=429` / `category=rate_limited` | Provider rate limit | Wait or change provider tier/model |
| `status=5xx` / `category=provider` | Provider-side failure | Wait and retry later |
| No QR file | Already paired, or QR expired | Check `./deploy.sh pairing-status`; re-pair only if intentionally required |
| Unauthorized sender gets no reply | Allowlist working as designed | Add the number to `OPS_ALLOWED_NUMBERS` and restart |
| Backend health reported unavailable | `OPS_BACKEND_HEALTH_URL` unset by design | Do not change backend security config to enable it |

---

## 14. Changes explicitly excluded

- No modification of `school-os-api/deploy/azure/*`, `school-os-api/deploy/oci/*`, existing Compose files, GitHub Actions, Cloudflare Pages or server configuration.
- No changes to PostgreSQL, Redis, ClamAV, Portainer or Beszel.
- No published ports for this assistant.
- No root privileges for the assistant or diagnostics containers.
- No deployment pipeline or unattended restart loop beyond Compose `restart: unless-stopped`.

---

## 15. Security reminder

- Never print `.env`, API keys, tokens, WhatsApp JIDs, pairing QR payloads or captured evidence into shared logs or chat.
- The QR payload is a credential; delete the local copy after scanning.
- The filtered Docker proxy is GET-only and is not reachable from the assistant container.
- Application logs are deliberately designed to contain only fixed messages, tool names, durations, statuses and error categories.
