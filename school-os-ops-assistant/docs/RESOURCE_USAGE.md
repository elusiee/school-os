# Resource usage

## Initial estimates — estimates, not measurements

Before Stage 3 measurements, the conservative planning figures are:

| Component | Estimated steady RAM | Estimated active RAM | Notes |
|---|---|---|---|
| `ops-assistant` (Go + SQLite + whatsmeow) | 30–60 MB | 60–120 MB short spikes | Idle between messages; one LLM call per query. |
| `ops-diagnostics` (Go) | 15–30 MB | 30–60 MB | Fixed reads; bounded log scan. |
| `ops-socket-proxy` | 10–20 MB | 20–30 MB | Pinned third-party image. |
| **Total (estimate)** | **~55–110 MB** | **~110–210 MB spikes** | No local model, no polling, no dashboards, no extra DB. |

These are **estimates only**. They are not guarantees and are not measured container RSS.

## Conservative budget before any deployment proposal

| Resource | Budget |
|---|---|
| Container memory limits | assistant 160 MB, diagnostics 96 MB, proxy 64 MB (`docker-compose.yml`) |
| Planned total cap | 320 MB |
| CPU | Near-idle; brief single-core spikes during log scans or LLM response formatting |
| Disk | Session DB a few MB; captures ≤ 20 files × 2 MB = 40 MB; images tens of MB each |
| Network | Outbound HTTPS to WhatsApp and chosen LLM; no inbound published ports |
| Background work | None. No polling, no schedulers, no metrics exporter |

## Local measurement harness (implemented)

`internal/measure/measure_test.go` provides:

- `TestLocalResourceSample`: logs Go heap allocation before/after a bounded redaction workload. Output is explicitly labelled `LOCAL ESTIMATE (not container RSS)`.
- `BenchmarkRedactionWorkload`: `-benchmem` allocation per operation.

Run with `make measure`. These numbers describe the Go process only, not container memory, and depend on the local runtime.

## Stage 3 measured results (local Windows, Go 1.25.0 toolchain)

These are **measured** process-local numbers from this machine, not container RSS and not a guarantee for the Azure VM:

| Measurement | Result |
|---|---|
| `TestLocalResourceSample` heap before / after | 316 KiB → 430 KiB |
| Total allocated during sample | 1,460 KiB |
| Bytes processed by sample | 43,500 |
| `BenchmarkRedactionWorkload` | 25,621,066 ns/op, 1,434,983 B/op, 17,130 allocs/op |
| Benchmark environment | windows/amd64, Intel Core i7-6600U @ 2.60 GHz, 4 logical CPUs |

Interpretation: the redaction workload allocates heavily but is bounded and only runs on diagnostic excerpts, not continuously. **No container RSS was measured** because Docker is not available locally. The RAM figures in the first table remain estimates.

## Limitations of local measurements

- Docker is not available in the local environment, so `docker stats` RSS cannot be measured here.
- Actual container memory includes the Go runtime, page cache behaviour, SQLite pages and the OS; it is usually higher than heap allocation.
- WhatsApp protocol traffic and hosted LLM latency cannot be reproduced locally.
- Real measurement must happen in Stage 3 on a reviewed, isolated environment — not on the production Azure server without separate approval.

## Cost controls

- One LLM call per authorized message, no retries or tool loops.
- Prompt evidence capped by `OPS_MAX_CONTEXT_BYTES` (48 KB default), output by `OPS_LLM_MAX_OUTPUT_TOKENS` (800).
- Per-sender rate limits plus global concurrency cap.
- Tool count capped at four per message; log lines/bytes/window/matches capped.
