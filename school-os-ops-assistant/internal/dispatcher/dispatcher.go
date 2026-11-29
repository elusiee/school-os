// Package dispatcher executes allowlisted diagnostic tools deterministically.
// The LLM never executes tools and never supplies free-form arguments.
package dispatcher

import (
	"context"
	"encoding/json"
	"log"
	"net/url"
	"strings"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/diagnostics"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
	"github.com/elusiee/school-os-ops-assistant/internal/tools"
)

// Request is a tool invocation produced by the application-side intent classifier.
type Request struct {
	Tool string         `json:"tool"`
	Args map[string]any `json:"args"`
}

// Evidence is one bounded, redacted diagnostic result.
type Evidence struct {
	Tool        string            `json:"tool"`
	Args        map[string]string `json:"args"`
	Data        json.RawMessage   `json:"data,omitempty"`
	Unavailable bool              `json:"unavailable"`
	Error       string            `json:"error,omitempty"`
	CollectedAt string            `json:"collected_at"`
}

// Dispatcher validates and executes diagnostic requests.
type Dispatcher struct {
	client      *diagnostics.Client
	redactor    *redact.Redactor
	containers  []string
	targets     []string
	maxTools    int
	maxBytes    int
	callTimeout time.Duration
	logger      *log.Logger
}

// New creates a dispatcher with strict, fixed limits.
func New(client *diagnostics.Client, r *redact.Redactor, containers, targets []string, maxTools, maxBytes int, callTimeout time.Duration, logger *log.Logger) *Dispatcher {
	return &Dispatcher{
		client: client, redactor: r, containers: containers, targets: targets,
		maxTools: maxTools, maxBytes: maxBytes, callTimeout: callTimeout,
		logger: logger,
	}
}

func (d *Dispatcher) logf(format string, args ...any) {
	if d.logger != nil {
		d.logger.Printf(format, args...)
	}
}

// Execute validates args, calls one allowlisted endpoint and returns bounded evidence.
func (d *Dispatcher) Execute(ctx context.Context, req Request) (Evidence, error) {
	started := time.Now()
	d.logf("tool execution started: tool=%s", req.Tool)
	args, err := tools.Validate(req.Tool, req.Args, d.containers, d.targets)
	if err != nil {
		d.logf("tool validation failed: tool=%s category=invalid_arguments", req.Tool)
		return Evidence{Tool: req.Tool, Error: "invalid tool arguments", CollectedAt: time.Now().UTC().Format(time.RFC3339)}, err
	}
	q := url.Values{}
	for k, v := range args {
		q.Set(k, v)
	}
	callCtx, cancel := context.WithTimeout(ctx, d.callTimeout)
	defer cancel()
	body, err := d.client.Fetch(callCtx, req.Tool, q)
	if err != nil {
		category := diagnosticErrorCategory(err)
		d.logf("tool execution failed: tool=%s category=%s elapsed=%s", req.Tool, category, time.Since(started))
		return Evidence{
			Tool: req.Tool, Args: args, Error: d.redactor.Redact(category),
			Unavailable: true, CollectedAt: time.Now().UTC().Format(time.RFC3339),
		}, nil
	}
	bounded := d.redactor.RedactBytes(body, d.maxBytes)
	if !json.Valid([]byte(bounded)) {
		d.logf("tool evidence serialized as string: tool=%s", req.Tool)
	}
	unavailable := strings.Contains(bounded, `"available":false`) || strings.Contains(bounded, "unavailable")
	if unavailable {
		d.logf("tool reported unavailable: tool=%s", req.Tool)
	}
	ev := Evidence{
		Tool: req.Tool, Args: args,
		Data:        safeEvidenceData(bounded),
		Unavailable: unavailable,
		CollectedAt: time.Now().UTC().Format(time.RFC3339),
	}
	d.logf("tool execution completed: tool=%s elapsed=%s unavailable=%t", req.Tool, time.Since(started), unavailable)
	return ev, nil
}

// safeEvidenceData guarantees that Data is valid JSON. Redaction can replace
// numeric JSON values with markers such as [REDACTED_NUMBER], which would make
// a RawMessage invalid and silently break prompt serialization downstream.
// Invalid redacted bytes are preserved as a JSON string instead of being
// dropped, so the LLM still receives the redacted evidence.
func safeEvidenceData(bounded string) json.RawMessage {
	raw := json.RawMessage(bounded)
	if json.Valid(raw) {
		return raw
	}
	quoted, err := json.Marshal(bounded)
	if err == nil && json.Valid(quoted) {
		return quoted
	}
	return json.RawMessage(`"[EVIDENCE_UNAVAILABLE]"`)
}

// ExecuteAll runs at most maxTools requests and never fails the whole plan on one error.
func (d *Dispatcher) ExecuteAll(ctx context.Context, reqs []Request) []Evidence {
	if len(reqs) > d.maxTools {
		reqs = reqs[:d.maxTools]
	}
	out := make([]Evidence, 0, len(reqs))
	seen := map[string]bool{}
	for _, req := range reqs {
		key := req.Tool + ":" + mapKey(req.Args)
		if seen[key] || !diagnostics.KnownTool(req.Tool) {
			d.logf("tool execution skipped: tool=%s category=duplicate_or_unknown", req.Tool)
			continue
		}
		seen[key] = true
		ev, _ := d.Execute(ctx, req)
		out = append(out, ev)
	}
	return out
}

func mapKey(m map[string]any) string {
	parts := make([]string, 0, len(m))
	for k, v := range m {
		parts = append(parts, k+"="+stringify(v))
	}
	sortStrings(parts)
	return strings.Join(parts, "&")
}

func stringify(v any) string {
	if s, ok := v.(string); ok {
		return s
	}
	b, _ := json.Marshal(v)
	return string(b)
}

func sortStrings(s []string) {
	for i := 1; i < len(s); i++ {
		for j := i; j > 0 && s[j] < s[j-1]; j-- {
			s[j], s[j-1] = s[j-1], s[j]
		}
	}
}

// diagnosticErrorCategory maps a diagnostics client error to a fixed category.
// Raw error text is never stored in Evidence.Error or sent to the LLM: it can
// contain endpoints, statuses or other infrastructure details.
func diagnosticErrorCategory(err error) string {
	if err == nil {
		return ""
	}
	msg := err.Error()
	switch {
	case strings.Contains(msg, "not allowlisted"):
		return "tool_not_allowlisted"
	case strings.Contains(msg, "status"):
		return "diagnostics_status_error"
	case strings.Contains(msg, "unreachable"), strings.Contains(msg, "timed out"), strings.Contains(msg, "deadline"):
		return "diagnostics_unreachable"
	default:
		return "diagnostics_error"
	}
}
