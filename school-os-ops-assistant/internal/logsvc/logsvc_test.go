package logsvc

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

func newTestService(t *testing.T, dir string) *Service {
	t.Helper()
	r, err := redact.New(nil, true, true)
	if err != nil {
		t.Fatal(err)
	}
	s := New(dir, r, 500, 65536, 24*time.Hour, 100)
	// Fixture entries are at 10:00-10:02Z; keep the clock inside a 1h window.
	s.now = func() time.Time { return time.Date(2026, 11, 27, 11, 0, 0, 0, time.UTC) }
	return s
}

func TestFiltersRedactsAndGroups(t *testing.T) {
	dir := t.TempDir()
	content := strings.Join([]string{
		`{"timestamp":"2026-11-27T10:00:00Z","level":"INFO","logger":"App","message":"startup ok"}`,
		`{"timestamp":"2026-11-27T10:01:00Z","level":"ERROR","logger":"App","message":"DB connection failed password=hunter2secret","stack_trace":"at com.example.Db.connect(Db.java:12)"}`,
		`{"timestamp":"2026-11-27T10:02:00Z","level":"ERROR","logger":"App","message":"DB connection failed password=hunter2secret","stack_trace":"at com.example.Db.connect(Db.java:12)"}`,
		`{"timestamp":"2026-11-26T09:00:00Z","level":"ERROR","logger":"App","message":"old error should be filtered by window"}`,
	}, "\n")
	if err := os.WriteFile(filepath.Join(dir, jsonName), []byte(content), 0600); err != nil {
		t.Fatal(err)
	}
	res := newTestService(t, dir).Fetch(Query{
		Lines: 100, MaxBytes: 65536, Window: time.Hour,
		Severity: "ERROR", Keyword: "connection",
	})
	if len(res.Entries) != 2 {
		t.Fatalf("expected 2 entries, got %d", len(res.Entries))
	}
	if strings.Contains(res.Entries[0].Message, "hunter2secret") {
		t.Fatal("secret survived redaction")
	}
	if res.Entries[0].StackTrace == "" {
		t.Fatal("stack trace not extracted")
	}
	if len(res.Patterns) != 1 || res.Patterns[0].Count != 2 {
		t.Fatalf("repeated pattern not detected: %+v", res.Patterns)
	}
}

func TestLineLimitAndTextFallback(t *testing.T) {
	dir := t.TempDir()
	var lines []string
	for i := 0; i < 20; i++ {
		lines = append(lines, "2026-11-27 10:00:00.000 INFO  App : line "+string(rune('a'+i%26)))
	}
	if err := os.WriteFile(filepath.Join(dir, textName), []byte(strings.Join(lines, "\n")), 0600); err != nil {
		t.Fatal(err)
	}
	res := newTestService(t, dir).Fetch(Query{Lines: 5, MaxBytes: 65536, Window: time.Hour})
	if len(res.Entries) != 5 {
		t.Fatalf("line limit not enforced: %d", len(res.Entries))
	}
	if !res.Truncated {
		t.Fatal("truncation flag not set")
	}
}

func TestUnavailableWhenNoLogFile(t *testing.T) {
	res := newTestService(t, t.TempDir()).Fetch(Query{Lines: 10, MaxBytes: 4096, Window: time.Hour})
	if res.Unavailable == "" {
		t.Fatal("expected unavailable reason")
	}
}

func TestByteCap(t *testing.T) {
	dir := t.TempDir()
	lines := []string{}
	for i := 0; i < 10; i++ {
		lines = append(lines, `{"timestamp":"2026-11-27T10:00:00Z","level":"INFO","message":"`+strings.Repeat("x", 200)+`"}`)
	}
	_ = os.WriteFile(filepath.Join(dir, jsonName), []byte(strings.Join(lines, "\n")), 0600)
	res := newTestService(t, dir).Fetch(Query{Lines: 10, MaxBytes: 300, Window: time.Hour})
	if len(res.Entries) == 0 || len(res.Entries) >= 10 {
		t.Fatalf("byte cap not applied: %d entries", len(res.Entries))
	}
}
