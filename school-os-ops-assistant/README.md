# School OS Ops Assistant

A lightweight, self-hosted, **read-only** observability assistant for the School OS Azure VM and backend application, accessed through a private WhatsApp allowlist.

This is a **separate project** at the repository root. It does not modify the Spring Boot backend, frontends, existing Compose deployments, GitHub Actions, Cloudflare Pages or any server configuration. It does not deploy and does not perform remediation.

## What it does

- Answers questions about host CPU, memory, swap, uptime, load, network interfaces and Docker container health.
- Reads **recent backend application log excerpts** from the existing `school-mgt-backend-data` volume, redacts secrets, and explains errors in plain English with evidence separated from hypotheses.
- Creates bounded, redacted local diagnostic captures on request.
- Uses a hosted LLM API only to interpret already-collected evidence. The LLM cannot execute tools, shell commands or Docker commands.

## What it deliberately does not do

- No arbitrary shell, no `exec` API, no unrestricted Docker API, no host root.
- No starting/stopping/deleting containers, no deploys, no remediation, no config changes.
- No reading `.env` files, secrets, SSH keys, database records or unrelated volumes.
- No unsolicited WhatsApp messages; no Telegram integration; no local model.

## Quick local build (no server access)

```powershell
cd school-os-ops-assistant
go mod download
go build ./...
go build -tags whatsapp_whatsmeow ./...   # production WhatsApp transport
```

Tests are implemented but are reserved for Stage 3:

```powershell
go test ./...
```

Never create a real `.env` in the repository. Use `.env.example` as the reference.

## Project layout

```text
school-os-ops-assistant/
├── cmd/ops-assistant/          # AI-facing process (WhatsApp, dispatcher, LLM)
├── cmd/ops-diagnostics/        # restricted read-only diagnostic API
├── internal/
│   ├── app/                    # authorization-first message pipeline
│   ├── auth/ ratelimit/ sanitize/
│   ├── whatsapp/               # whatsmeow adapter + mock transport
│   ├── intent/ tools/ dispatcher/
│   ├── diagnostics/            # assistant-side fixed HTTP client
│   ├── diagnosticsvc/          # diagnostics-side fixed HTTP server
│   ├── dockerc/ hoststatus/ logsvc/
│   ├── redact/ capture/ llm/ response/ measure/
├── docs/                       # architecture, security, setup, deployment review
├── Dockerfile.assistant
├── Dockerfile.diagnostics
├── docker-compose.yml
├── .env.example
└── Makefile
```

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Security and Docker API exposure](docs/SECURITY.md)
- [Threat model](docs/THREAT_MODEL.md)
- [WhatsApp setup](docs/WHATSAPP_SETUP.md)
- [LLM setup](docs/LLM_SETUP.md)
- [Logs and redaction](docs/LOGS_AND_REDACTION.md)
- [Diagnostic interface](docs/DIAGNOSTIC_INTERFACE.md)
- [Configuration](docs/CONFIGURATION.md)
- [Testing](docs/TESTING.md)
- [Resource usage](docs/RESOURCE_USAGE.md)
- [Deployment (future review only)](docs/DEPLOYMENT.md)
- [Capabilities and limitations](docs/CAPABILITIES_AND_LIMITATIONS.md)

**Status: Stage 2 — source code, tests, documentation and future-review deployment configuration only. Nothing has been deployed or run against the Azure server.**
