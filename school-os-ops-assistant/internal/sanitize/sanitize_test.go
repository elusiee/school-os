package sanitize

import (
	"strings"
	"testing"
)

func TestCleanRemovesControlCharactersAndBoundsLength(t *testing.T) {
	got := Clean("hello\x00\r\nworld\t\x01end", 20)
	if strings.ContainsAny(got, "\x00\r\n\t\x01") {
		t.Fatalf("control characters survived: %q", got)
	}
	if got != "hello world end" {
		t.Fatalf("unexpected output %q", got)
	}
	long := Clean(strings.Repeat("a", 100), 10)
	if len(long) != 10 {
		t.Fatalf("length not bounded: %d", len(long))
	}
}
