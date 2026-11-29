// Package intent maps natural-language questions to a small, fixed diagnostic
// plan. It is deterministic: the LLM is not involved in choosing tools.
package intent

import (
	"regexp"
	"strconv"
	"strings"

	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
)

// Plan is an application-side diagnostic plan.
type Plan struct {
	Requests []dispatcher.Request
	Capture  bool
}

var countRE = regexp.MustCompile(`(?i)(?:last|recent|show)\D{0,30}?(\d{1,3})\s+(?:log\s+)?lines?`)
var windowRE = regexp.MustCompile(`(?i)(?:last|within|in)\s+(\d{1,3})\s*(minute|minutes|hour|hours|day|days)`)
var searchRE = regexp.MustCompile(`(?i)(?:search|find|look)\s+(?:the\s+)?(?:backend\s+)?logs?\s+(?:for|about)\s+([A-Za-z0-9 _.:/@-]{2,120})`)

// Classify builds a bounded diagnostic plan from an authorized user message.
func Classify(text string, maxTools int) Plan {
	lower := strings.ToLower(strings.TrimSpace(text))
	plan := Plan{}
	if containsAny(lower, "capture", "investigate", "diagnostic report", "save this investigation", "after the last deployment") {
		plan.Capture = true
	}
	add := func(tool string, args map[string]any) {
		if len(plan.Requests) >= maxTools {
			return
		}
		plan.Requests = append(plan.Requests, dispatcher.Request{Tool: tool, Args: args})
	}
	lines := parseCount(text, 100)
	window := parseWindow(text, "1h")

	switch {
	case containsAny(lower, "slow", "high cpu", "memory pressure", "disk full"):
		add("server_status", nil)
		add("cpu_status", nil)
		add("memory_status", nil)
		add("disk_status", nil)
	case containsAny(lower, "still running", "is the backend", "backend up", "container status"):
		add("container_status", nil)
		add("backend_health", nil)
	case containsAny(lower, "stack trace", "exception", "repeated error"):
		add("backend_logs", map[string]any{"lines": lines, "window": "24h", "severity": "ERROR", "context": true})
	case containsAny(lower, "database connection", "redis connection", "authentication", "authorization", "login error"):
		keyword := firstKeyword(lower, "database connection", "redis connection", "authentication", "authorization", "login")
		add("backend_log_search", map[string]any{"keyword": keyword, "lines": 60, "window": window, "severity": "ERROR"})
		add("container_status", nil)
	case containsAny(lower, "latest errors", "recent errors", "what errors", "errors happened", "why is the backend returning errors"):
		add("backend_logs", map[string]any{"lines": lines, "window": window, "severity": "ERROR"})
		add("container_status", nil)
	case containsAny(lower, "search", "find errors", "find logs", "look for"):
		keyword := "error"
		if m := searchRE.FindStringSubmatch(text); len(m) > 1 {
			keyword = strings.TrimSpace(m[1])
		}
		add("backend_log_search", map[string]any{"keyword": keyword, "lines": 60, "window": window})
	case containsAny(lower, "log", "what happened", "summarize", "today", "deployment"):
		add("backend_logs", map[string]any{"lines": lines, "window": window})
	default:
		add("server_status", nil)
		add("container_status", nil)
	}

	if plan.Capture {
		if !hasTool(plan, "server_status") {
			add("server_status", nil)
		}
		if !hasTool(plan, "container_status") {
			add("container_status", nil)
		}
		if !hasTool(plan, "backend_logs") && !hasTool(plan, "backend_log_search") {
			add("backend_logs", map[string]any{"lines": 50, "window": "1h", "severity": "ERROR"})
		}
	}
	return plan
}

func hasTool(p Plan, name string) bool {
	for _, r := range p.Requests {
		if r.Tool == name {
			return true
		}
	}
	return false
}

func containsAny(s string, terms ...string) bool {
	for _, t := range terms {
		if strings.Contains(s, t) {
			return true
		}
	}
	return false
}

func firstKeyword(s string, options ...string) string {
	for _, o := range options {
		if strings.Contains(s, o) {
			return o
		}
	}
	return "error"
}

func parseCount(text string, def int) int {
	m := countRE.FindStringSubmatch(text)
	if len(m) < 2 {
		return def
	}
	n, err := strconv.Atoi(m[1])
	if err != nil || n < 1 {
		return def
	}
	if n > 500 {
		return 500
	}
	return n
}

func parseWindow(text string, def string) string {
	m := windowRE.FindStringSubmatch(text)
	if len(m) < 3 {
		if strings.Contains(strings.ToLower(text), "today") {
			return "24h"
		}
		return def
	}
	n, err := strconv.Atoi(m[1])
	if err != nil || n <= 0 {
		return def
	}
	unit := strings.ToLower(m[2])
	if strings.HasPrefix(unit, "hour") {
		n *= 60
	} else if strings.HasPrefix(unit, "day") {
		n *= 1440
	}
	for _, candidate := range []struct {
		mins int
		name string
	}{{15, "15m"}, {30, "30m"}, {60, "1h"}, {360, "6h"}, {1440, "24h"}} {
		if n <= candidate.mins {
			return candidate.name
		}
	}
	return "24h"
}
