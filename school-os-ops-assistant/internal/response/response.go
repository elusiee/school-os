// Package response builds evidence-grounded prompts and bounded WhatsApp replies.
package response

import (
	"encoding/json"
	"fmt"
	"sort"
	"strings"
	"unicode/utf8"

	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
)

const systemPrompt = `You are a read-only infrastructure and application observability assistant for School OS.
You are not an administrator and you cannot execute anything.
Rules you must follow:
1. Use only the evidence provided in the user message.
2. Separate "Observed evidence" from "Hypotheses" in your answer.
3. Never invent log lines, metrics, causes, timestamps or endpoints.
4. If a source is marked unavailable, say exactly that it is unavailable and name the reason given.
5. Never suggest or claim to run shell commands, Docker commands, deployments, restarts, remediation or configuration changes. You may describe next steps for the human operator to consider, clearly labelled as suggestions.
6. Never repeat secrets, tokens, passwords, cookies or personal data.
7. Keep the answer short, plain and factual. Prefer short bullet points.
8. Distinguish confirmed facts from speculation explicitly.`

const buildInstruction = "Answer the question using only this evidence. Label observed facts and hypotheses separately. If evidence is unavailable, state that plainly."

// BuildMeta describes non-sensitive prompt-construction outcomes for logging.
type BuildMeta struct {
	Fallback  bool
	Truncated bool
}

// Build returns the system and user prompts for one LLM call.
// The user prompt is always valid, non-empty JSON whenever a question is
// supplied, so serialization failures can never leave the LLM without context.
func Build(question string, evidence []dispatcher.Evidence, maxBytes int) (string, string, BuildMeta) {
	meta := BuildMeta{}
	b, fallback := marshalEvidence(question, evidence, false)
	meta.Fallback = fallback
	if maxBytes > 0 && len(b) > maxBytes {
		b = shrinkPayload(question, evidence, maxBytes)
		meta.Truncated = true
	}
	return systemPrompt, string(b), meta
}

// marshalEvidence serializes the prompt payload. If RawMessage data is invalid
// or marshaling otherwise fails, it retries with all evidence data represented
// as JSON strings. The final fallback is still a valid, non-empty JSON object.
// The boolean reports whether a fallback representation was used.
func marshalEvidence(question string, evidence []dispatcher.Evidence, stringify bool) ([]byte, bool) {
	forced := false
	for _, e := range evidence {
		if len(e.Data) > 0 && !json.Valid(e.Data) {
			forced = true
			break
		}
	}
	if forced && !stringify {
		return marshalEvidence(question, evidence, true)
	}

	items := make([]dispatcher.Evidence, 0, len(evidence))
	if stringify {
		for _, e := range evidence {
			cp := e
			if len(cp.Data) > 0 && !json.Valid(cp.Data) {
				quoted, err := json.Marshal(string(cp.Data))
				if err == nil {
					cp.Data = quoted
				}
			}
			items = append(items, cp)
		}
	} else {
		items = append(items, evidence...)
	}

	payload := map[string]any{
		"question":    question,
		"evidence":    items,
		"instruction": buildInstruction,
	}
	b, err := json.Marshal(payload)
	if err == nil && len(b) > 0 {
		return b, stringify
	}
	if !stringify {
		return marshalEvidence(question, evidence, true)
	}
	b, _ = json.Marshal(map[string]any{
		"question":    question,
		"evidence":    []dispatcher.Evidence{},
		"instruction": buildInstruction,
	})
	if len(b) > 0 {
		return b, true
	}
	return []byte(`{"question":"","evidence":[],"instruction":""}`), true
}

// shrinkPayload reduces evidence without ever slicing JSON or UTF-8 at an
// arbitrary byte offset. It truncates data strings on rune boundaries, then
// drops evidence entries, then truncates the question on rune boundaries.
func shrinkPayload(question string, evidence []dispatcher.Evidence, maxBytes int) []byte {
	for _, limit := range []int{8192, 2048, 512, 128, 0} {
		b, _ := marshalEvidence(question, truncateEvidenceRunes(evidence, limit), true)
		if len(b) <= maxBytes {
			return b
		}
	}
	for n := len(evidence) - 1; n >= 0; n-- {
		b, _ := marshalEvidence(question, evidence[:n], true)
		if len(b) <= maxBytes {
			return b
		}
	}
	q := []rune(question)
	for n := len(q); n >= 0; n-- {
		b, _ := marshalEvidence(string(q[:n]), nil, true)
		if len(b) <= maxBytes {
			return b
		}
	}
	b, _ := marshalEvidence("", nil, true)
	return b
}

func truncateEvidenceRunes(evidence []dispatcher.Evidence, limit int) []dispatcher.Evidence {
	out := make([]dispatcher.Evidence, len(evidence))
	copy(out, evidence)
	for i := range out {
		runes := []rune(string(out[i].Data))
		if len(runes) <= limit {
			continue
		}
		quoted, err := json.Marshal(string(runes[:limit]) + "...[truncated]")
		if err == nil {
			out[i].Data = quoted
		}
	}
	return out
}

// Format appends a deterministic evidence footer and bounds the reply length.
func Format(answer string, evidence []dispatcher.Evidence, captureID string, maxChars int) string {
	answer = strings.TrimSpace(answer)
	tools := make([]string, 0, len(evidence))
	missing := make([]string, 0)
	for _, e := range evidence {
		if e.Error != "" || e.Unavailable {
			missing = append(missing, e.Tool)
		} else {
			tools = append(tools, e.Tool)
		}
	}
	var footer strings.Builder
	footer.WriteString("\n\nSources used: ")
	if len(tools) == 0 {
		footer.WriteString("none")
	} else {
		footer.WriteString(strings.Join(tools, ", "))
	}
	if len(missing) > 0 {
		footer.WriteString("\nUnavailable: ")
		footer.WriteString(strings.Join(missing, ", "))
	}
	if captureID != "" {
		footer.WriteString("\nCapture: ")
		footer.WriteString(captureID)
	}
	limit := maxChars
	if limit <= 0 || limit > 4096 {
		limit = 3500
	}
	f := truncateRunesToBytes(footer.String(), limit/2)
	if len(answer)+len(f) > limit {
		answer = truncateRunesToBytes(answer, limit-len(f))
	}
	return answer + f
}

// truncateRunesToBytes bounds a string by bytes without splitting a UTF-8 rune.
func truncateRunesToBytes(s string, maxBytes int) string {
	if maxBytes <= 0 {
		return ""
	}
	var b strings.Builder
	used := 0
	for _, r := range s {
		n := utf8.RuneLen(r)
		if n < 0 {
			n = 1
		}
		if used+n > maxBytes {
			break
		}
		b.WriteRune(r)
		used += n
	}
	return b.String()
}

// Fallback produces a concise, human-readable summary when the LLM API fails.
// It never prints raw JSON (which appears escaped in WhatsApp) and never
// exceeds a small number of short facts per evidence item.
func Fallback(evidence []dispatcher.Evidence) string {
	var b strings.Builder
	b.WriteString("The explanation service is unavailable. Observed evidence:\n")
	for _, e := range evidence {
		b.WriteString("- ")
		b.WriteString(e.Tool)
		if e.Unavailable || e.Error != "" {
			detail := e.Error
			if detail == "" {
				detail = "unavailable"
			}
			b.WriteString(": unavailable (")
			b.WriteString(truncateRunesToBytes(detail, 80))
			b.WriteString(")")
			continue
		}
		facts := fallbackFacts(e.Data, 4)
		if len(facts) == 0 {
			raw := string(e.Data)
			if len(raw) > 160 {
				raw = truncateRunesToBytes(raw, 160) + "..."
			}
			facts = []string{raw}
		}
		b.WriteString(": ")
		b.WriteString(strings.Join(facts, ", "))
	}
	return b.String()
}

func fallbackFacts(data json.RawMessage, limit int) []string {
	var v any
	if err := json.Unmarshal(data, &v); err != nil || v == nil {
		return nil
	}
	return collectFacts(v, limit)
}

func collectFacts(v any, limit int) []string {
	out := []string{}
	if limit <= 0 {
		return out
	}
	m, ok := v.(map[string]any)
	if !ok {
		return out
	}
	keys := make([]string, 0, len(m))
	for k := range m {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	for _, k := range keys {
		if len(out) >= limit || skipFactKey(k) {
			continue
		}
		switch child := m[k].(type) {
		case map[string]any:
			out = append(out, collectFacts(child, limit-len(out))...)
		case []any:
			if len(child) > 0 {
				if nested, ok := child[0].(map[string]any); ok {
					out = append(out, collectFacts(nested, limit-len(out))...)
				}
			}
		default:
			if m[k] == nil {
				continue
			}
			out = append(out, k+"="+truncateRunesToBytes(fmt.Sprint(m[k]), 60))
		}
	}
	return out
}

func skipFactKey(k string) bool {
	lower := strings.ToLower(k)
	for _, needle := range []string{"token", "password", "secret", "cookie", "credential", "api_key", "private"} {
		if strings.Contains(lower, needle) {
			return true
		}
	}
	switch lower {
	case "id", "image", "source", "collected_at", "at", "tool", "args", "data", "unavailable", "error":
		return true
	}
	return false
}
