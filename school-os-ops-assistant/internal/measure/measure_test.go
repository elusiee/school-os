// Package measure contains local resource-sampling utilities.
// Values printed here are process-local estimates, not container RSS and not guarantees.
package measure

import (
	"runtime"
	"strings"
	"testing"

	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

func memStats() runtime.MemStats {
	var m runtime.MemStats
	runtime.GC()
	runtime.ReadMemStats(&m)
	return m
}

func sampleWorkload(r *redact.Redactor) string {
	line := "2026-11-27 10:00:00 ERROR App : request failed token=supersecret password=hunter2"
	var b strings.Builder
	for i := 0; i < 500; i++ {
		b.WriteString(r.Redact(line))
		b.WriteByte('\n')
	}
	return b.String()
}

func TestLocalResourceSample(t *testing.T) {
	r, err := redact.New(nil, true, true)
	if err != nil {
		t.Fatal(err)
	}
	before := memStats()
	out := sampleWorkload(r)
	after := memStats()
	t.Logf("LOCAL ESTIMATE (not container RSS): heap alloc before=%d KiB after=%d KiB, total allocated=%d KiB, bytes processed=%d",
		before.Alloc/1024, after.Alloc/1024, (after.TotalAlloc-before.TotalAlloc)/1024, len(out))
}

func BenchmarkRedactionWorkload(b *testing.B) {
	r, _ := redact.New(nil, true, true)
	b.ReportAllocs()
	for i := 0; i < b.N; i++ {
		_ = sampleWorkload(r)
	}
}
