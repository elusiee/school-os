// Package ratelimit provides bounded per-sender rate limiting.
package ratelimit

import (
	"sync"
	"time"
)

type counters struct {
	minuteStart time.Time
	minuteUsed  int
	hourStart   time.Time
	hourUsed    int
	lastSeen    time.Time
}

// Limiter implements fixed-window minute and hour limits per normalized sender.
type Limiter struct {
	mu        sync.Mutex
	entries   map[string]*counters
	perMinute int
	perHour   int
	maxKeys   int
	now       func() time.Time
}

// New creates a limiter. now is injectable for deterministic tests.
func New(perMinute, perHour int, now func() time.Time) *Limiter {
	if now == nil {
		now = time.Now
	}
	return &Limiter{
		entries:   map[string]*counters{},
		perMinute: perMinute,
		perHour:   perHour,
		maxKeys:   1000,
		now:       now,
	}
}

// Allow consumes one token for key and reports whether the message may proceed.
func (l *Limiter) Allow(key string) bool {
	l.mu.Lock()
	defer l.mu.Unlock()

	now := l.now().UTC()
	c, ok := l.entries[key]
	if !ok {
		if len(l.entries) >= l.maxKeys {
			l.cleanupLocked(now)
		}
		if len(l.entries) >= l.maxKeys {
			return false
		}
		c = &counters{minuteStart: now, hourStart: now}
		l.entries[key] = c
	}
	if now.Sub(c.minuteStart) >= time.Minute {
		c.minuteStart, c.minuteUsed = now, 0
	}
	if now.Sub(c.hourStart) >= time.Hour {
		c.hourStart, c.hourUsed = now, 0
	}
	// Do not consume quota for a rejected message; otherwise a burst of
	// blocked messages would extend the denial beyond the configured window.
	if c.minuteUsed+1 > l.perMinute || c.hourUsed+1 > l.perHour {
		c.lastSeen = now
		return false
	}
	c.lastSeen = now
	c.minuteUsed++
	c.hourUsed++
	return true
}

func (l *Limiter) cleanupLocked(now time.Time) {
	for k, c := range l.entries {
		if now.Sub(c.lastSeen) > 2*time.Hour {
			delete(l.entries, k)
		}
	}
}
