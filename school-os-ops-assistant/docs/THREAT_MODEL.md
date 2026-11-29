# Threat model

| Threat | Mitigation | Residual risk |
|---|---|---|
| Unauthorized WhatsApp sender queries server state | Allowlist checked before all work; groups denied by default; silent drop | JID spoofing is hard but not impossible; no human identity proof |
| Prompt injection via message text | No LLM tool access; deterministic intent classifier; closed argument schemas; no path/command arguments | LLM may still produce misleading prose; answers carry deterministic source footer |
| LLM asks for or constructs shell/Docker commands | No execution interface exists anywhere in the project; system prompt forbids it | None within this project |
| Compromised assistant process | No Docker socket, no host mounts, no log volume, no LLM-to-tool bridge; separate network | Can read its own session DB and captures and use its LLM key |
| Compromised diagnostics process | No socket, no LLM key, no WhatsApp; read-only mounts; fixed endpoints; bounded output | Can read host proc/sys metadata and the backend logs subpath |
| Exploit of filtered proxy | GET-only, mutation endpoints disabled, pinned digest, internal network, no published ports | A proxy vulnerability could expose read-only Docker metadata |
| Secret leakage in logs sent to LLM | Redaction in three places, bounded excerpts, configurable extra patterns | Novel secret formats may not match patterns |
| Excessive cost or resource use | One LLM call per message, max four tools, timeouts, bounded context/output, rate limits, no polling | A high volume of authorized messages still costs API calls |
| Capture abuse or disk growth | Application-only writes, size cap, count/age retention, 0600 files, private volume | Local disk still bounded by configured caps |
| Nginx/Tailscale/health assumptions | Sources report "unavailable" unless explicitly configured by operator | Partial observability until reviewed on server |
| Existing infrastructure modified | No changes to existing Compose, workflows, secrets or server config; separate project and network | Deployment step still requires explicit approval |

## Trust boundaries

1. WhatsApp network → `ops-assistant` (allowlist boundary).
2. `ops-assistant` → `ops-diagnostics` (fixed endpoint + token boundary).
3. `ops-diagnostics` → filtered proxy (GET-only boundary).
4. `ops-diagnostics` → hosted LLM (none: LLM never receives raw log files, only bounded redacted excerpts, and never calls back into the system).
