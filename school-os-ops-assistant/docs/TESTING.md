# Testing (Stage 3 instructions)

Tests are written but intentionally not executed during Stage 2. All tests use mocks/temp directories: no Azure server, no production credentials, no real WhatsApp session and no real LLM calls.

## Commands (local only)

```powershell
cd school-os-ops-assistant
go test ./...
go test ./... -race
go test ./internal/measure -run TestLocalResourceSample -v
go test ./internal/measure -run '^$' -bench BenchmarkRedactionWorkload -benchmem
go vet ./...
go build ./...
go build -tags whatsapp_whatsmeow ./...
```

Docker is not installed in the local environment, so the Compose file can only be reviewed locally (e.g. `docker compose config` on a machine where Docker is available). Do not build or run the images against the server.

## Coverage map

| Requirement | Test |
|---|---|
| WhatsApp authorization | `internal/auth/allowlist_test.go` |
| Unauthorized rejection / no work performed | `internal/app/app_test.go` |
| Tool dispatcher authorization | `internal/dispatcher/dispatcher_test.go` |
| Argument validation | `internal/dispatcher/dispatcher_test.go` |
| Log retrieval limits | `internal/logsvc/logsvc_test.go`, `internal/diagnosticsvc/server_test.go` |
| Log filtering | `internal/logsvc/logsvc_test.go` |
| Log/secret redaction | `internal/redact/redact_test.go`, `internal/logsvc/logsvc_test.go` |
| Diagnostic output limits | `internal/logsvc/logsvc_test.go`, `internal/dispatcher/dispatcher_test.go` |
| LLM failure handling | `internal/llm/client_test.go`, `internal/app/app_test.go` |
| Request timeouts | `internal/llm/client_test.go` |
| Diagnostic capture | `internal/capture/capture_test.go`, `internal/app/app_test.go` |
| Retention | `internal/capture/capture_test.go` |
| Input handling | `internal/sanitize/sanitize_test.go` |
| Security boundaries | `internal/app/app_test.go`, `internal/diagnosticsvc/server_test.go` |
| Resource measurement harness | `internal/measure/measure_test.go` |

## Mock data

`internal/logsvc/logsvc_test.go` generates JSONL and text log fixtures in temp directories. HTTP servers are `httptest` instances. No fixture contains real personal data or credentials.

## Stage 3 execution results

Executed on the local machine with `GOTOOLCHAIN=go1.25.0` (installed default `go1.24.1` cannot build the module without the downloaded 1.25 toolchain):

| Command | Result |
|---|---|
| `go test ./...` | PASS (all packages) |
| `go test -tags whatsapp_whatsmeow ./...` | PASS (all packages) |
| `go test -race ./...` | PASS (all packages) |
| `go vet ./...` | PASS |
| `go build ./...` | PASS |
| `go build -tags whatsapp_whatsmeow ./...` | PASS |
| `make measure` | Not runnable: `make` is not installed locally; equivalent `go test` benchmark commands were run directly (see RESOURCE_USAGE.md). |
| `docker compose config` | Not runnable: Docker/Compose is not installed locally. |

Defects found and fixed during Stage 3: invalid RE2 repeat count in the private-key redaction pattern; quoted JSON secret fields bypassing redaction; rejected rate-limit messages consuming quota; missing pure-Go SQLite driver import; a test clock outside its fixture window; an httptest handler that blocked shutdown; a Windows-specific permission assertion. All were fixed and the suites re-run to PASS.

## What will not be tested locally

Real WhatsApp linking, the actual Azure Docker socket proxy, real backend log files, real actuator health and hosted LLM billing. These require explicit, separate approval and are out of scope for Stage 3 local testing.
