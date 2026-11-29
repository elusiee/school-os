package intent

import "testing"

func has(p Plan, tool string) bool {
	for _, r := range p.Requests {
		if r.Tool == tool {
			return true
		}
	}
	return false
}

func TestLogAndErrorQuestions(t *testing.T) {
	p := Classify("Show me the last 100 backend log lines", 4)
	if !has(p, "backend_logs") {
		t.Fatal("expected backend_logs")
	}
	if p.Requests[0].Args["lines"] != 100 {
		t.Fatalf("unexpected line count %v", p.Requests[0].Args["lines"])
	}

	p = Classify("What errors happened in the last 30 minutes?", 4)
	if !has(p, "backend_logs") || p.Requests[0].Args["window"] != "30m" || p.Requests[0].Args["severity"] != "ERROR" {
		t.Fatalf("unexpected error plan: %+v", p.Requests)
	}
}

func TestSearchAndInvestigation(t *testing.T) {
	p := Classify("search the backend logs for database connection errors", 4)
	if !has(p, "backend_log_search") {
		t.Fatal("expected log search")
	}
	p = Classify("investigate the backend issue and capture diagnostics", 4)
	if !p.Capture || !has(p, "server_status") || !has(p, "container_status") {
		t.Fatalf("unexpected investigation plan: %+v", p)
	}
}

func TestPlanIsBounded(t *testing.T) {
	p := Classify("why is my server slow and show logs and errors and containers and health and disk", 4)
	if len(p.Requests) > 4 {
		t.Fatalf("plan exceeds max tools: %d", len(p.Requests))
	}
}
