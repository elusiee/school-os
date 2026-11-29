package response

import (
	"encoding/json"
	"strings"
	"testing"
	"unicode/utf8"

	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
)

func TestBuildHandlesInvalidEvidenceData(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "server_status",
		Data: json.RawMessage(`{"value":[REDACTED_NUMBER]}`), // invalid JSON
	}}
	system, user, meta := Build("what is the server status?", evidence, 48000)
	if system == "" || !strings.Contains(system, "read-only") {
		t.Fatal("system prompt missing")
	}
	if user == "" {
		t.Fatal("user prompt must not be empty when evidence exists")
	}
	if !json.Valid([]byte(user)) {
		t.Fatalf("user prompt is not valid JSON: %s", user)
	}
	if !meta.Fallback {
		t.Fatal("expected serialization fallback")
	}
	if !strings.Contains(user, "server_status") {
		t.Fatalf("evidence lost from prompt: %s", user)
	}
}

func TestBuildTruncatesLargeEvidenceSafely(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "container_status",
		Data: json.RawMessage(`"` + strings.Repeat("a", 100000) + `"`),
	}}
	_, user, meta := Build("status", evidence, 1000)
	if !meta.Truncated {
		t.Fatal("expected truncation")
	}
	if user == "" || !json.Valid([]byte(user)) {
		t.Fatalf("truncated prompt is empty or invalid JSON: %q", user)
	}
	if len(user) > 1200 {
		t.Fatalf("truncation did not bound prompt: %d bytes", len(user))
	}
	if !strings.Contains(user, "[truncated]") {
		t.Fatalf("truncation marker missing: %s", user)
	}
}

func TestBuildTruncationIsUTF8Safe(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "backend_logs",
		Data: json.RawMessage(`"` + strings.Repeat("é", 5000) + `"`),
	}}
	_, user, _ := Build("logs", evidence, 800)
	if !utf8.ValidString(user) {
		t.Fatal("prompt contains invalid UTF-8")
	}
	if !json.Valid([]byte(user)) {
		t.Fatalf("prompt is not valid JSON: %q", user)
	}
}

func TestFormatTruncatesUTF8Safely(t *testing.T) {
	out := Format(strings.Repeat("é", 2000), []dispatcher.Evidence{{Tool: "server_status"}}, "", 100)
	if !utf8.ValidString(out) {
		t.Fatalf("reply contains invalid UTF-8: %q", out)
	}
	if len(out) > 100 {
		t.Fatalf("reply exceeds limit: %d bytes", len(out))
	}
}

func TestFormatFooterTruncatesUTF8Safely(t *testing.T) {
	out := Format("ok", nil, strings.Repeat("é", 200), 40)
	if !utf8.ValidString(out) {
		t.Fatalf("footer contains invalid UTF-8: %q", out)
	}
	if len(out) > 40 {
		t.Fatalf("footer exceeds limit: %d bytes", len(out))
	}
}

func TestFallbackTruncatesUTF8Safely(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "backend_logs",
		Data: json.RawMessage(strings.Repeat("é", 1000)),
	}}
	out := Fallback(evidence)
	if !utf8.ValidString(out) {
		t.Fatalf("fallback contains invalid UTF-8: %q", out)
	}
	if !strings.Contains(out, "...") {
		t.Fatalf("fallback truncation marker missing: %q", out)
	}
}

func TestFallbackIsReadableNotEscapedJSON(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "server_status",
		Data: json.RawMessage(`{"uptime_seconds":123.5,"memory":{"total_kb":16384}}`),
	}}
	out := Fallback(evidence)
	if strings.Contains(out, `{\"`) || strings.Contains(out, `"uptime_seconds"`) {
		t.Fatalf("fallback still contains raw JSON: %q", out)
	}
	if !strings.Contains(out, "uptime_seconds=123.5") || !strings.Contains(out, "total_kb=16384") {
		t.Fatalf("fallback lost useful evidence: %q", out)
	}
}

func TestMarshalEvidenceFallbackIsNonEmptyAndValid(t *testing.T) {
	evidence := []dispatcher.Evidence{{
		Tool: "disk_status",
		Data: json.RawMessage(`{"used":[REDACTED_NUMBER]}`),
	}}
	b, fallback := marshalEvidence("disk?", evidence, false)
	if !fallback {
		t.Fatal("expected fallback for invalid RawMessage")
	}
	if len(b) == 0 || !json.Valid(b) {
		t.Fatalf("fallback payload is empty or invalid: %q", b)
	}
	if !strings.Contains(string(b), "disk_status") {
		t.Fatalf("fallback dropped evidence: %s", b)
	}
}
