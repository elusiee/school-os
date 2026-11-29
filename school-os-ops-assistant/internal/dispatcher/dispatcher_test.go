package dispatcher

import (
	"bytes"
	"context"
	"encoding/json"
	"io"
	"log"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/diagnostics"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

func setup(t *testing.T, handler http.HandlerFunc) *Dispatcher {
	t.Helper()
	srv := httptest.NewServer(handler)
	t.Cleanup(srv.Close)
	r, _ := redact.New(nil, true, true)
	return New(diagnostics.New(srv.URL, "token", 2*time.Second), r,
		[]string{"school-mgt-backend"}, []string{"dns"}, 4, 24000, 2*time.Second,
		log.New(io.Discard, "", 0))
}

func TestValidToolCallAndArgumentValidation(t *testing.T) {
	d := setup(t, func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/v1/backend/logs" || r.URL.Query().Get("lines") != "25" {
			t.Errorf("unexpected request: %s", r.URL.String())
		}
		_, _ = w.Write([]byte(`{"entries":[{"message":"ok"}]}`))
	})
	ev, err := d.Execute(context.Background(), Request{Tool: "backend_logs", Args: map[string]any{"lines": 25}})
	if err != nil || ev.Error != "" {
		t.Fatalf("valid call failed: %v %+v", err, ev)
	}
	if _, err := d.Execute(context.Background(), Request{Tool: "delete_container"}); err == nil {
		t.Fatal("unknown tool accepted")
	}
	if _, err := d.Execute(context.Background(), Request{Tool: "backend_logs", Args: map[string]any{"lines": 999999}}); err == nil {
		t.Fatal("out-of-range argument accepted")
	}
	if _, err := d.Execute(context.Background(), Request{Tool: "backend_logs", Args: map[string]any{"command": "rm -rf /"}}); err == nil {
		t.Fatal("unknown argument accepted")
	}
	if _, err := d.Execute(context.Background(), Request{Tool: "network_checks", Args: map[string]any{"target": "evil-host"}}); err == nil {
		t.Fatal("unauthorized network target accepted")
	}
}

func TestUnreachableServiceIsReportedNotInvented(t *testing.T) {
	d := setup(t, func(w http.ResponseWriter, r *http.Request) { w.WriteHeader(http.StatusForbidden) })
	ev, err := d.Execute(context.Background(), Request{Tool: "server_status"})
	if err != nil {
		t.Fatal(err)
	}
	if !ev.Unavailable || ev.Error == "" {
		t.Fatal("failed source must be reported as unavailable")
	}
}

func TestExecutePreservesInvalidRedactedJSONAsValidEvidence(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		_, _ = w.Write([]byte(`{"value":12345678901234567890}`))
	}))
	t.Cleanup(srv.Close)
	r, err := redact.New([]string{`\d+`}, true, true)
	if err != nil {
		t.Fatal(err)
	}
	var logs bytes.Buffer
	d := New(diagnostics.New(srv.URL, "token", 2*time.Second), r,
		nil, nil, 4, 24000, 2*time.Second, log.New(&logs, "", 0))

	ev, err := d.Execute(context.Background(), Request{Tool: "server_status"})
	if err != nil {
		t.Fatal(err)
	}
	if !json.Valid(ev.Data) {
		t.Fatalf("Evidence.Data is not valid JSON: %s", ev.Data)
	}
	if !strings.Contains(string(ev.Data), "REDACTED") {
		t.Fatalf("redacted content was lost: %s", ev.Data)
	}
	if !strings.Contains(logs.String(), "tool execution started") ||
		!strings.Contains(logs.String(), "tool execution completed") ||
		!strings.Contains(logs.String(), "serialized as string") {
		t.Fatalf("missing operational logs: %s", logs.String())
	}
	if strings.Contains(logs.String(), srv.URL) || strings.Contains(logs.String(), "token") {
		t.Fatalf("logs leaked endpoint or token: %s", logs.String())
	}
}

func TestDiagnosticErrorIsSanitized(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte("SECRET_BODY_MARKER"))
	}))
	t.Cleanup(srv.Close)
	r, _ := redact.New(nil, true, true)
	var logs bytes.Buffer
	d := New(diagnostics.New(srv.URL, "token", 2*time.Second), r,
		nil, nil, 4, 24000, 2*time.Second, log.New(&logs, "", 0))

	ev, err := d.Execute(context.Background(), Request{Tool: "server_status"})
	if err != nil {
		t.Fatal(err)
	}
	if ev.Error == "" {
		t.Fatal("expected a diagnostic error category")
	}
	for _, leak := range []string{srv.URL, "SECRET_BODY_MARKER", "token"} {
		if strings.Contains(ev.Error, leak) || strings.Contains(logs.String(), leak) {
			t.Fatalf("diagnostic error leaked %q: error=%q logs=%q", leak, ev.Error, logs.String())
		}
	}
	if !strings.Contains(logs.String(), "diagnostics_status_error") {
		t.Fatalf("missing error category in logs: %s", logs.String())
	}
}

func TestExecuteAllIsBounded(t *testing.T) {
	calls := 0
	d := setup(t, func(w http.ResponseWriter, r *http.Request) {
		calls++
		_, _ = w.Write([]byte(`{"ok":true}`))
	})
	reqs := make([]Request, 10)
	for i := range reqs {
		reqs[i] = Request{Tool: "server_status"}
	}
	ev := d.ExecuteAll(context.Background(), reqs)
	if len(ev) != 1 || calls != 1 {
		t.Fatalf("expected dedupe/limit, got %d evidence and %d calls", len(ev), calls)
	}
}
