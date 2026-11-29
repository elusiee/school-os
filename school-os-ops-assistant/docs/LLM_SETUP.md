# LLM setup

## Configuration

All settings come from the environment; no key is in source code.

| Variable | Purpose |
|---|---|
| `OPS_LLM_BASE_URL` | OpenAI-compatible Chat Completions base. The client appends `/chat/completions`. For Groq this **must** be `https://api.groq.com/openai/v1`; for OpenAI use `https://api.openai.com/v1`. |
| `OPS_LLM_API_KEY` | Hosted API key. Never logged, never written to captures. |
| `OPS_LLM_MODEL` | Model ID, selected by you. |
| `OPS_LLM_TIMEOUT` | HTTP timeout (default `30s`), also bounded per request context. |
| `OPS_LLM_MAX_OUTPUT_TOKENS` | Output cap (default `800`). |
| `OPS_LLM_TEMPERATURE` | Default `0.2` for factual answers. |
| `OPS_MAX_CONTEXT_BYTES` | Hard cap on serialized evidence sent to the model. |

Any provider exposing the OpenAI-compatible endpoint shape can be used, including lower-cost hosted models. Prices and model names change frequently; choose a current low-cost model from your provider's own pricing page and verify data-processing terms before enabling. Do not hardcode a model name in source.

Groq note: the OpenAI-compatible base is `https://api.groq.com/openai/v1`. Setting only `https://api.groq.com` (or `/openai`) makes the client POST to the wrong path and returns a fast HTTP 404. `OPS_LLM_MODEL` must be a currently supported Groq model ID; an invalid or retired model also returns HTTP 404. Failed requests now log the HTTP status, a fixed error category and a sanitized provider message — never the key, prompt or evidence.

## Call discipline

- Exactly **one** Chat Completions call per authorized message.
- No function calling, no tool loop, no streaming, no retries.
- Non-2xx responses, timeouts and malformed responses produce a deterministic fallback reply containing only the already-collected, redacted evidence plus a clear "explanation service unavailable" notice.
- The system prompt instructs the model to separate observed evidence from hypotheses, never claim actions, and state "unavailable" for missing sources.
- The application appends a deterministic `Sources used` / `Unavailable` footer so the reply remains grounded even if the model drifts.

## Privacy

Only bounded, redacted excerpts and the user's question leave the machine. No raw log files, no `.env` values, no credentials, no database records. Treat the LLM provider as a third-party processor and review its retention policy.
