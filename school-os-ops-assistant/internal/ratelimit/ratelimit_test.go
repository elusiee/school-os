package ratelimit

import (
	"testing"
	"time"
)

func TestMinuteAndHourLimits(t *testing.T) {
	now := time.Date(2026, 11, 27, 10, 0, 0, 0, time.UTC)
	l := New(2, 3, func() time.Time { return now })
	if !l.Allow("1555") || !l.Allow("1555") {
		t.Fatal("first two messages should be allowed")
	}
	if l.Allow("1555") {
		t.Fatal("third message in the same minute should be blocked")
	}
	now = now.Add(2 * time.Minute)
	if !l.Allow("1555") {
		t.Fatal("message in a later minute should be allowed")
	}
	if l.Allow("1555") {
		t.Fatal("hourly limit should still be enforced")
	}
}

func TestLimitsArePerSender(t *testing.T) {
	l := New(1, 10, time.Now)
	if !l.Allow("111") || !l.Allow("222") {
		t.Fatal("limits must be per sender")
	}
	if l.Allow("111") {
		t.Fatal("sender limit not enforced")
	}
}
