package diagnosticsvc

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

func testConfig(t *testing.T) config.DiagnosticsConfig {
	t.Helper()
	dir := t.TempDir()
	_ = os.WriteFile(filepath.Join(dir, "school-os-api.jsonl"), []byte(`{"timestamp":"2026-11-27T10:00:00Z","level":"INFO","message":"ok"}`), 0600)
	return config.DiagnosticsConfig{
		ListenAddr: "127.0.0.1:0", Token: "0123456789abcdef",
		LogDir: dir, MaxLogLines: 500, MaxLogBytes: 65536,
		MaxWindow: 24 * time.Hour, MaxSearchResults: 100,
		HostProcDir: t.TempDir(), HostSysDir: t.TempDir(),
		TailscaleIface: "tailscale0", RequestTimeout: time.Second,
	}
}

func testServer(t *testing.T, cfg config.DiagnosticsConfig) *httptest.Server {
	t.Helper()
	r, _ := redact.New(nil, true, true)
	s := New(cfg, r, []string{"school-mgt-backend"}, "http://127.0.0.1:1")
	srv := httptest.NewServer(s.Handler())
	t.Cleanup(srv.Close)
	return srv
}

func do(srv *httptest.Server, method, path, token string) (*http.Response, string) {
	req, _ := http.NewRequest(method, srv.URL+path, nil)
	if token != "" {
		req.Header.Set("X-Ops-Token", token)
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		panic(err)
	}
	defer resp.Body.Close()
	buf := make([]byte, 8192)
	n, _ := resp.Body.Read(buf)
	return resp, string(buf[:n])
}

func TestTokenAndMethodAreEnforced(t *testing.T) {
	srv := testServer(t, testConfig(t))
	if resp, _ := do(srv, http.MethodGet, "/v1/backend/logs", ""); resp.StatusCode != http.StatusForbidden {
		t.Fatalf("missing token accepted: %d", resp.StatusCode)
	}
	if resp, _ := do(srv, http.MethodPost, "/v1/backend/logs", "0123456789abcdef"); resp.StatusCode != http.StatusMethodNotAllowed {
		t.Fatalf("POST accepted: %d", resp.StatusCode)
	}
}

func TestLogEndpointIsBounded(t *testing.T) {
	srv := testServer(t, testConfig(t))
	resp, body := do(srv, http.MethodGet, "/v1/backend/logs?lines=999999&severity=ERROR", "0123456789abcdef")
	if resp.StatusCode != http.StatusOK || !strings.Contains(body, "entries") {
		t.Fatalf("unexpected response %d: %s", resp.StatusCode, body)
	}
	var parsed map[string]any
	if err := json.Unmarshal([]byte(body), &parsed); err != nil {
		t.Fatalf("invalid JSON: %s", err)
	}
}

func TestUnavailableSourcesAreReported(t *testing.T) {
	srv := testServer(t, testConfig(t))
	_, health := do(srv, http.MethodGet, "/v1/backend/health", "0123456789abcdef")
	if !strings.Contains(health, "not explicitly authorized") {
		t.Fatalf("health should be unavailable: %s", health)
	}
	_, netCheck := do(srv, http.MethodGet, "/v1/network/checks?target=unknown", "0123456789abcdef")
	if !strings.Contains(netCheck, "not in the operator allowlist") {
		t.Fatalf("unauthorized target not rejected: %s", netCheck)
	}
	_, nginx := do(srv, http.MethodGet, "/v1/nginx/status", "0123456789abcdef")
	if !strings.Contains(nginx, `"available":false`) || !strings.Contains(nginx, "nginx") {
		t.Fatalf("nginx should be unavailable: %s", nginx)
	}
}
