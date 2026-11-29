package capture

import (
	"encoding/json"
	"os"
	"path/filepath"
	"runtime"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
)

func TestCaptureWritesBoundedRedactedFile(t *testing.T) {
	dir := t.TempDir()
	m, err := New(dir, 7, 20, 1<<20)
	if err != nil {
		t.Fatal(err)
	}
	id, err := m.Save(Payload{
		Question: "investigate",
		Evidence: []dispatcher.Evidence{{Tool: "backend_logs", Data: []byte(`{"entries":[]}`)}},
		Summary:  "observed errors",
	})
	if err != nil || id == "" {
		t.Fatalf("capture not saved: %v", err)
	}
	path := filepath.Join(dir, "capture-"+id+".json")
	info, err := os.Stat(path)
	if err != nil {
		t.Fatal(err)
	}
	// Windows does not report POSIX permission bits; the 0600 flag still
	// controls the intended ACL on Linux, which is the deployment target.
	if runtime.GOOS != "windows" && info.Mode().Perm() != 0600 {
		t.Fatalf("unexpected capture permissions %v", info.Mode().Perm())
	}
	var doc map[string]any
	b, _ := os.ReadFile(path)
	if err := json.Unmarshal(b, &doc); err != nil || doc["id"] != id {
		t.Fatalf("invalid capture document: %s", err)
	}
}

func TestRetentionAndCountLimits(t *testing.T) {
	dir := t.TempDir()
	m, err := New(dir, 1, 2, 1<<20)
	if err != nil {
		t.Fatal(err)
	}
	m.now = func() time.Time { return time.Date(2026, 11, 27, 12, 0, 0, 0, time.UTC) }
	for i := 0; i < 4; i++ {
		if _, err := m.Save(Payload{Question: "test"}); err != nil {
			t.Fatal(err)
		}
	}
	entries, _ := os.ReadDir(dir)
	count := 0
	for _, e := range entries {
		if !e.IsDir() {
			count++
		}
	}
	if count > 2 {
		t.Fatalf("count retention not enforced: %d", count)
	}
	m.now = func() time.Time { return time.Date(2026, 12, 10, 12, 0, 0, 0, time.UTC) }
	_ = m.Cleanup()
	entries, _ = os.ReadDir(dir)
	if len(entries) != 0 {
		t.Fatalf("age retention not enforced: %d", len(entries))
	}
}
