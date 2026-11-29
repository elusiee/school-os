# Logs, redaction and diagnostic captures

## Log source (from repository inspection)

The backend uses Logback (`school-os-api/src/main/resources/logback-spring.xml`) with:

- `LOG_PATH` = `/app/storage/logs` in Docker (`docker/run-backend.ps1:52`).
- `APPLICATION_NAME` = `school-os-api`.
- Structured `school-os-api.jsonl` (LogstashEncoder: `timestamp`, `level`, `logger`, `thread`, `message`, stack-trace fields) and text `school-os-api.log`.
- Rolling archives `archived/school-os-api-yyyy-MM-dd-i.{jsonl,log}.gz`, 50 MB per file, 30 days, 2 GB total cap.

The volume `school-mgt-backend-data` is mounted at `/app/storage` in the existing Compose files. This project mounts only its `logs` subpath, read-only, via Compose `volume.subpath`. If your Compose version does not support `volume.subpath`, the reviewed fallback is to mount the whole volume read-only while keeping the code-level allowlist to `school-os-api.jsonl`, `school-os-api.log` and strict archive-name regexes. **Never** add write access.

`docker logs` is deliberately not used: the existing filtered proxy has `ALLOW_LOGS: 0`, and persistent application files are a better source.

## Retrieval and filtering

| Limit | Default | Maximum / rule |
|---|---|---|
| Lines | 100 | 500 (`OPS_MAX_LOG_LINES`) |
| Bytes | 64 KiB | 1 MiB config cap; response further bounded |
| Time window | 1h from classifier | 24h (`OPS_MAX_LOG_WINDOW`); enums 15m/30m/1h/6h/24h |
| Matches | 100 | `OPS_MAX_SEARCH_RESULTS` |
| Context around error | 0 | 5 lines each side |
| Archived files | at most 2 | only filenames matching a strict date/number regex inside the window |

- Severity filter: `ERROR`, `WARN`, `INFO`, `DEBUG`, `ALL`.
- Keyword search is literal case-insensitive substring matching — no regex from the model, avoiding ReDoS.
- Request correlation: `RequestAuditFilter` writes `requestId` into MDC and into `Request completed:`/`Request failed:` messages. The text pattern has no `%X{requestId}` token, so JSON field availability must be verified at deployment. The `request_id` filter searches the message text and accepts only `[A-Za-z0-9._-]{1,80}`.
- Stack traces are taken from JSON `stack_trace`/`exception` fields and from indented continuation lines in text logs.
- Repeated exceptions are normalized (UUIDs, long hex and long numbers replaced with `*`) and counted, with first/last timestamps.

## Redaction

Runs in the diagnostics service, after dispatcher collection and on the final reply. Fixed detections:

- JWT-looking three-part tokens.
- `Authorization` / `Proxy-Authorization` including Bearer and Basic.
- `Bearer` tokens.
- `Cookie` / `Set-Cookie` headers.
- `password`, `passwd`, `pwd`, `secret`, `token`, `api_key`, `apikey`, `access_key`, `client_secret`, `private_key` key/value pairs.
- Database URLs with inline credentials (`postgres://user:pass@…`, MySQL, MongoDB, Redis, AMQP).
- PEM private-key blocks.
- Card-like digit sequences.
- Email addresses (`OPS_REDACT_EMAILS`, default true).
- Phone-like digit sequences (`OPS_REDACT_PHONES`, default true).
- Extra operator regexes from `OPS_REDACT_EXTRA_PATTERNS`; invalid regexes fail startup.

Redaction is best-effort. Never assume it is complete. Only bounded excerpts are sent onward.

## Diagnostic captures

- Created only when the user asks to investigate/capture; written by application code, never by the LLM.
- JSON files in `OPS_CAPTURE_DIR`, mode `0600`, directory mode `0700`, private volume, not published.
- Contain timestamp, question, redacted evidence, identified patterns and a short redacted summary.
- Bounded by `OPS_CAPTURE_MAX_BYTES`; retention by `OPS_CAPTURE_RETENTION_DAYS` and `OPS_CAPTURE_MAX_COUNT`.
- Cleanup runs at startup and after each write — no background polling.
- No database records, secrets, unrestricted system dumps or raw log files are stored.
