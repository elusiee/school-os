# Capabilities and limitations

## Supported questions (examples)

- "Show me the last 100 backend log lines."
- "Show me the latest errors." / "What errors happened in the last 30 minutes?"
- "Search the backend logs for database connection errors."
- "Show me the stack trace for the latest exception."
- "Find errors related to authentication."
- "Summarize what happened to the application today."
- "Is the backend still running?"
- "Why is my server slow?" (returns facts first, labelled hypotheses second)
- "Investigate the backend issue and capture diagnostics."

## Capabilities

- Private WhatsApp allowlist with silent rejection of unauthorized senders.
- CPU, memory, swap, uptime, load average, interface counters.
- Docker container status, restart counts and one-shot resource samples via a filtered GET-only proxy.
- Docker disk usage (explicitly not host filesystem usage).
- Bounded, redacted backend log retrieval, severity/time/keyword/request-ID filters, stack-trace extraction, repeated-exception grouping.
- Correlation by requestId where present in log messages.
- Optional, explicitly authorized backend health and nginx probes; otherwise explicit "unavailable".
- Tailscale interface-level state; network checks to predefined targets.
- Redacted local diagnostic captures with retention.
- Evidence-grounded hosted-LLM explanations with deterministic source footer.

## Limitations

- Unofficial WhatsApp client: account restriction/ban risk; session expiry; protocol breakage; no official support.
- Text only; groups denied by default; no media, calls, broadcasts or status updates.
- No arbitrary shell, no unrestricted Docker API, no writes, no remediation, no deploys, no infrastructure changes.
- No host filesystem free-space measurement; only Docker disk usage is available unless a safe future source is approved.
- No nginx status by default (nothing in repo defines nginx); no Tailscale peer list.
- Backend health disabled unless `OPS_BACKEND_HEALTH_URL` is explicitly set; no changes to backend security or network made to enable it.
- Redaction is heuristic; novel secrets may survive. Evidence is still sent to a third-party LLM.
- Not a log aggregation system, not an APM, not an alerting system, not an autonomous agent.
- Stage 2 delivers source and configuration only; no deployment or server-side installation.
- Resource figures are estimates until Stage 3 measurements are reviewed.
