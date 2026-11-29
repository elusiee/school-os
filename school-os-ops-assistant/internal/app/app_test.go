package app

import (
	"bytes"
	"context"
	"log"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/auth"
	"github.com/elusiee/school-os-ops-assistant/internal/capture"
	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/diagnostics"
	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
	"github.com/elusiee/school-os-ops-assistant/internal/llm"
	"github.com/elusiee/school-os-ops-assistant/internal/ratelimit"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
	"github.com/elusiee/school-os-ops-assistant/internal/whatsapp"
)

type harness struct {
	app       *App
	transport *whatsapp.MockTransport
	diagHits  *atomic.Int32
	llmHits   *atomic.Int32
	logs      *bytes.Buffer
	dir       string
}

func newHarness(t *testing.T, llmStatus int, perMinute int) *harness {
	t.Helper()
	dir := t.TempDir()
	var diagHits, llmHits atomic.Int32
	diagSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		diagHits.Add(1)
		_, _ = w.Write([]byte(`{"entries":[{"level":"ERROR","message":"database connection failed"}]}`))
	}))
	llmSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		llmHits.Add(1)
		if llmStatus != http.StatusOK {
			w.WriteHeader(llmStatus)
			return
		}
		_, _ = w.Write([]byte(`{"choices":[{"message":{"content":"Observed evidence: errors. Hypotheses: database issue."}}]}`))
	}))
	t.Cleanup(func() { diagSrv.Close(); llmSrv.Close() })

	cfg := config.Config{
		AllowedNumbers: []string{"15550102030"},
		RatePerMinute:  perMinute, RatePerHour: 1000, MaxConcurrent: 1,
		MaxInputChars: 2000, MaxContextBytes: 48000, MaxAnswerChars: 3500,
		CaptureDir: filepath.Join(dir, "captures"), CaptureRetentionDays: 7,
		CaptureMaxCount: 20, CaptureMaxBytes: 1 << 20,
	}
	r, _ := redact.New(nil, true, true)
	caps, err := capture.New(cfg.CaptureDir, 7, 20, 1<<20)
	if err != nil {
		t.Fatal(err)
	}
	transport := whatsapp.NewMockTransport()
	logs := &bytes.Buffer{}
	logger := log.New(logs, "", 0)
	disp := dispatcher.New(diagnostics.New(diagSrv.URL, "token", 2*time.Second), r,
		[]string{"school-mgt-backend"}, nil, 4, 24000, 2*time.Second, logger)
	a, err := New(Dependencies{
		Config: cfg, Allowlist: auth.New(cfg.AllowedNumbers, nil),
		Limiter:    ratelimit.New(perMinute, 1000, time.Now),
		Dispatcher: disp,
		LLM:        llm.New(llmSrv.URL, "key", "model", 2*time.Second, 100, 0.2),
		Captures:   caps, Redactor: r, Transport: transport, MaxTools: 4, Logger: logger,
	})
	if err != nil {
		t.Fatal(err)
	}
	return &harness{app: a, transport: transport, diagHits: &diagHits, llmHits: &llmHits, logs: logs, dir: dir}
}

func TestUnauthorizedSenderTriggersNoWork(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{From: "9990000000", Text: "show me backend logs"})
	if h.diagHits.Load() != 0 || h.llmHits.Load() != 0 || len(h.transport.Sent()) != 0 {
		t.Fatal("unauthorized sender reached diagnostics, LLM or received a reply")
	}
}

func TestAuthorizedFlowUsesDiagnosticsAndLLM(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{
		From: "15550102030", Chat: "15550102030@s.whatsapp.net",
		Text: "show me the last 10 backend log lines",
	})
	if h.diagHits.Load() == 0 || h.llmHits.Load() != 1 {
		t.Fatalf("expected diagnostics and one LLM call, got %d/%d", h.diagHits.Load(), h.llmHits.Load())
	}
	sent := h.transport.Sent()
	if len(sent) != 1 || !strings.Contains(sent[0].Text, "Observed evidence") {
		t.Fatalf("unexpected reply %+v", sent)
	}
}

func TestRateLimitBlocksFurtherCalls(t *testing.T) {
	h := newHarness(t, http.StatusOK, 1)
	in := whatsapp.Incoming{From: "15550102030", Chat: "chat", Text: "server status"}
	h.app.Handle(context.Background(), in)
	h.app.Handle(context.Background(), in)
	if h.llmHits.Load() != 1 {
		t.Fatalf("rate limit not enforced: %d LLM calls", h.llmHits.Load())
	}
}

func TestCaptureCreatedOnInvestigation(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{From: "15550102030", Chat: "chat", Text: "investigate the backend issue"})
	entries, _ := os.ReadDir(filepath.Join(h.dir, "captures"))
	if len(entries) != 1 {
		t.Fatalf("expected one capture, got %d", len(entries))
	}
}

func TestLLMFailureUsesDeterministicFallback(t *testing.T) {
	h := newHarness(t, http.StatusInternalServerError, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{From: "15550102030", Chat: "chat", Text: "what errors happened?"})
	sent := h.transport.Sent()
	if len(sent) != 1 || !strings.Contains(sent[0].Text, "Observed evidence:") {
		t.Fatalf("fallback not used: %+v", sent)
	}
}

func TestEmptyInputIsLogged(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{From: "15550102030", Text: "   "})
	if !strings.Contains(h.logs.String(), "message skipped: empty after sanitization") {
		t.Fatalf("missing empty-input log: %s", h.logs.String())
	}
	if h.llmHits.Load() != 0 || h.diagHits.Load() != 0 {
		t.Fatal("empty input should not trigger tools or LLM")
	}
}

func TestConcurrencyTimeoutIsLoggedSafely(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	started := make(chan struct{}, 1)
	release := make(chan struct{})
	blockingSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		select {
		case started <- struct{}{}:
		default:
		}
		<-release
		_, _ = w.Write([]byte(`{"choices":[{"message":{"content":"first answer"}}]}`))
	}))
	t.Cleanup(blockingSrv.Close)
	h.app.llm = llm.New(blockingSrv.URL, "key", "model", 10*time.Second, 100, 0.2)

	ctx := context.Background()
	done := make(chan struct{})
	go func() {
		defer close(done)
		h.app.Handle(ctx, whatsapp.Incoming{
			From: "15550102030", Chat: "15550102030@s.whatsapp.net",
			Text: "server status FIRSTSECRETMESSAGE",
		})
	}()
	<-started

	h.app.Handle(ctx, whatsapp.Incoming{
		From: "15550102030", Chat: "15550102030@s.whatsapp.net",
		Text: "server status SECONDSECRETMESSAGE",
	})
	close(release)
	<-done

	logs := h.logs.String()
	if !strings.Contains(logs, "message skipped: concurrency limit timeout") {
		t.Fatalf("missing concurrency timeout log: %s", logs)
	}
	for _, leak := range []string{
		"FIRSTSECRETMESSAGE", "SECONDSECRETMESSAGE", "15550102030", "@s.whatsapp.net",
	} {
		if strings.Contains(logs, leak) {
			t.Fatalf("concurrency timeout log leaked %q: %s", leak, logs)
		}
	}
}

func TestLLMFailureLogIncludesStatusWithoutLeakingSecrets(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	errSrv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusUnauthorized)
		_, _ = w.Write([]byte(`{"error":{"type":"invalid_request_error","message":"Invalid key gsk_SUPERSECRETKEY12345 for PROMPTMARKER"}}`))
	}))
	t.Cleanup(errSrv.Close)
	h.app.llm = llm.New(errSrv.URL, "test-key", "test-model", 2*time.Second, 100, 0.2)

	h.app.Handle(context.Background(), whatsapp.Incoming{
		From: "15550102030", Chat: "chat",
		Text: "server status PROMPTMARKER",
	})
	logs := h.logs.String()
	for _, marker := range []string{"llm request failed:", "status=401", "category=auth"} {
		if !strings.Contains(logs, marker) {
			t.Fatalf("missing log marker %q: %s", marker, logs)
		}
	}
	for _, leak := range []string{
		"gsk_SUPERSECRETKEY12345", "PROMPTMARKER", "15550102030", "test-key",
	} {
		if strings.Contains(logs, leak) {
			t.Fatalf("LLM failure log leaked %q: %s", leak, logs)
		}
	}
}

func TestOperationalLogsCoverPipelineWithoutLeakingSensitiveData(t *testing.T) {
	h := newHarness(t, http.StatusOK, 10)
	h.app.Handle(context.Background(), whatsapp.Incoming{
		From: "15550102030", Chat: "15550102030@s.whatsapp.net",
		Text: "show me the last 10 backend log lines SUPERSECRETMESSAGE",
	})
	logs := h.logs.String()
	for _, marker := range []string{
		"incoming message received", "message accepted by authorization",
		"intent classified", "tool execution started", "tool execution completed",
		"prompt constructed", "llm request started", "llm request completed", "reply delivered",
	} {
		if !strings.Contains(logs, marker) {
			t.Fatalf("missing log marker %q: %s", marker, logs)
		}
	}
	for _, leak := range []string{
		"15550102030", "SUPERSECRETMESSAGE", "database connection failed", "token", "key",
	} {
		if strings.Contains(logs, leak) {
			t.Fatalf("logs leaked sensitive value %q: %s", leak, logs)
		}
	}
}
