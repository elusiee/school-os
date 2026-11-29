// Package diagnosticsvc is the restricted diagnostics HTTP service.
// It exposes only fixed GET endpoints, has no shell, no write operations,
// no LLM and no WhatsApp. It never reads .env files or database data.
package diagnosticsvc

import (
	"context"
	"crypto/subtle"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/url"
	"regexp"
	"strconv"
	"strings"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/dockerc"
	"github.com/elusiee/school-os-ops-assistant/internal/hoststatus"
	"github.com/elusiee/school-os-ops-assistant/internal/logsvc"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

// Server serves bounded diagnostic data to the AI-facing assistant only.
type Server struct {
	cfg        config.DiagnosticsConfig
	host       *hoststatus.Reader
	logs       *logsvc.Service
	docker     *dockerc.Client
	redactor   *redact.Redactor
	containers map[string]bool
}

// New creates the diagnostics service.
func New(cfg config.DiagnosticsConfig, r *redact.Redactor, containers []string, dockerProxyURL string) *Server {
	allowed := map[string]bool{}
	for _, c := range containers {
		if c != "" {
			allowed[c] = true
		}
	}
	return &Server{
		cfg:        cfg,
		host:       hoststatus.New(cfg.HostProcDir, cfg.HostSysDir),
		logs:       logsvc.New(cfg.LogDir, r, cfg.MaxLogLines, cfg.MaxLogBytes, cfg.MaxWindow, cfg.MaxSearchResults),
		docker:     dockerc.New(dockerProxyURL, cfg.RequestTimeout),
		redactor:   r,
		containers: allowed,
	}
}

// Handler returns the HTTP handler with authentication and method checks.
func (s *Server) Handler() http.Handler {
	mux := http.NewServeMux()
	routes := map[string]http.HandlerFunc{
		"/v1/server/status":      s.serverStatus,
		"/v1/disk/status":        s.diskStatus,
		"/v1/memory/status":      s.memoryStatus,
		"/v1/cpu/status":         s.cpuStatus,
		"/v1/containers/status":  s.containerStatus,
		"/v1/containers/metrics": s.containerMetrics,
		"/v1/backend/logs":       s.backendLogs,
		"/v1/backend/health":     s.backendHealth,
		"/v1/nginx/status":       s.nginxStatus,
		"/v1/network/checks":     s.networkChecks,
		"/v1/tailscale/status":   s.tailscaleStatus,
	}
	for path, fn := range routes {
		p, f := path, fn
		mux.HandleFunc(p, s.guard(f))
	}
	mux.HandleFunc("/healthz", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		writeJSON(w, map[string]any{"ok": true})
	})
	return mux
}

func (s *Server) guard(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		supplied := r.Header.Get("X-Ops-Token")
		if subtle.ConstantTimeCompare([]byte(supplied), []byte(s.cfg.Token)) != 1 {
			http.Error(w, "forbidden", http.StatusForbidden)
			return
		}
		defer func() {
			if rec := recover(); rec != nil {
				http.Error(w, "internal error", http.StatusInternalServerError)
			}
		}()
		next(w, r)
	}
}

func (s *Server) serverStatus(w http.ResponseWriter, r *http.Request) {
	out := map[string]any{"at": time.Now().UTC().Format(time.RFC3339)}
	if v, err := s.host.Uptime(); err == nil {
		out["uptime"] = v
	} else {
		out["uptime"] = hoststatus.Unavailable("host /proc/uptime", "fixed read-only source not available")
	}
	if v, err := s.host.Load(); err == nil {
		out["load"] = v
	} else {
		out["load"] = hoststatus.Unavailable("host /proc/loadavg", "fixed read-only source not available")
	}
	if v, err := s.host.Memory(); err == nil {
		out["memory"] = v
	} else {
		out["memory"] = hoststatus.Unavailable("host /proc/meminfo", "fixed read-only source not available")
	}
	if v, err := s.docker.DiskUsage(r.Context()); err == nil {
		out["docker_disk_usage"] = v
	} else {
		out["docker_disk_usage"] = hoststatus.Unavailable("GET /system/df via filtered proxy", "proxy may not permit this endpoint")
	}
	out["host_filesystem_usage"] = hoststatus.Unavailable("host filesystem", "not mounted; no unrestricted host access is granted")
	writeJSON(w, out)
}

func (s *Server) diskStatus(w http.ResponseWriter, r *http.Request) {
	out := map[string]any{"host_filesystem": hoststatus.Unavailable("host filesystem", "not mounted by design")}
	if v, err := s.docker.DiskUsage(r.Context()); err == nil {
		out["docker_disk_usage"] = v
	} else {
		out["docker_disk_usage"] = hoststatus.Unavailable("GET /system/df via filtered proxy", "endpoint not permitted or proxy unreachable")
	}
	writeJSON(w, out)
}

func (s *Server) memoryStatus(w http.ResponseWriter, r *http.Request) {
	v, err := s.host.Memory()
	if err != nil {
		writeJSON(w, hoststatus.Unavailable("host /proc/meminfo", "fixed read-only source not available"))
		return
	}
	writeJSON(w, v)
}

func (s *Server) cpuStatus(w http.ResponseWriter, r *http.Request) {
	v, err := s.host.CPU()
	if err != nil {
		writeJSON(w, hoststatus.Unavailable("host /proc/stat", "fixed read-only source not available"))
		return
	}
	writeJSON(w, v)
}

func (s *Server) containerStatus(w http.ResponseWriter, r *http.Request) {
	containers, err := s.docker.Containers(r.Context())
	if err != nil {
		writeJSON(w, hoststatus.Unavailable("filtered Docker API", err.Error()))
		return
	}
	for i := range containers {
		if !s.containers[containers[i].Name] {
			continue
		}
		if info, err := s.docker.Inspect(r.Context(), containers[i].ID); err == nil {
			if n, ok := info["restart_count"]; ok {
				containers[i].RestartCount = toInt(n)
			}
		}
	}
	writeJSON(w, map[string]any{"containers": containers, "source": "GET /containers/json and /containers/{id}/json via filtered proxy"})
}

func (s *Server) containerMetrics(w http.ResponseWriter, r *http.Request) {
	containers, err := s.docker.Containers(r.Context())
	if err != nil {
		writeJSON(w, hoststatus.Unavailable("filtered Docker API", err.Error()))
		return
	}
	out := map[string]any{"source": "GET /containers/{id}/stats via filtered proxy", "samples": map[string]any{}}
	samples := map[string]any{}
	for _, c := range containers {
		if !s.containers[c.Name] {
			continue
		}
		if v, err := s.docker.Stats(r.Context(), c.ID); err == nil {
			samples[c.Name] = v
		}
	}
	out["samples"] = samples
	writeJSON(w, out)
}

func (s *Server) backendLogs(w http.ResponseWriter, r *http.Request) {
	q := logsvc.Query{
		Lines:        intParam(r, "lines", 100, 1, s.cfg.MaxLogLines),
		MaxBytes:     s.cfg.MaxLogBytes,
		Window:       windowParam(r, "window", time.Hour, s.cfg.MaxWindow),
		Severity:     enumParam(r, "severity", "ALL", []string{"ERROR", "WARN", "INFO", "DEBUG", "ALL"}),
		Keyword:      stringParam(r, "keyword", 120),
		RequestID:    requestIDParam(r),
		ContextLines: intParam(r, "context", 0, 0, 5),
	}
	writeJSON(w, s.logs.Fetch(q))
}

func (s *Server) backendHealth(w http.ResponseWriter, r *http.Request) {
	if !s.cfg.HealthURLAvailable() {
		writeJSON(w, hoststatus.Unavailable("backend actuator health", "not explicitly authorized; OPS_BACKEND_HEALTH_URL is unset"))
		return
	}
	writeJSON(w, s.probeURL(r.Context(), s.cfg.BackendHealthURL, "backend actuator health"))
}

func (s *Server) nginxStatus(w http.ResponseWriter, r *http.Request) {
	if s.cfg.NginxStatusURL == "" {
		writeJSON(w, hoststatus.Unavailable("nginx status", "no fixed read-only nginx source configured; nginx is not defined in this repository"))
		return
	}
	writeJSON(w, s.probeURL(r.Context(), s.cfg.NginxStatusURL, "nginx status"))
}

func (s *Server) networkChecks(w http.ResponseWriter, r *http.Request) {
	target := stringParam(r, "target", 80)
	addr, ok := s.cfg.NetworkTargets[target]
	if !ok || addr == "" {
		writeJSON(w, hoststatus.Unavailable("network target "+target, "target is not in the operator allowlist"))
		return
	}
	conn, err := net.DialTimeout("tcp", addr, s.cfg.RequestTimeout)
	if err != nil {
		writeJSON(w, map[string]any{"target": target, "reachable": false, "error": "connection failed"})
		return
	}
	_ = conn.Close()
	writeJSON(w, map[string]any{"target": target, "reachable": true, "checked_at": time.Now().UTC().Format(time.RFC3339)})
}

func (s *Server) tailscaleStatus(w http.ResponseWriter, r *http.Request) {
	v, err := s.host.Tailscale(s.cfg.TailscaleIface)
	if err != nil {
		writeJSON(w, hoststatus.Unavailable("tailscale interface", "fixed sysfs source not available"))
		return
	}
	writeJSON(w, v)
}

func (s *Server) probeURL(ctx context.Context, raw, source string) map[string]any {
	u, err := url.Parse(raw)
	if err != nil {
		return hoststatus.Unavailable(source, "invalid configured URL")
	}
	ctx, cancel := context.WithTimeout(ctx, s.cfg.RequestTimeout)
	defer cancel()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if err != nil {
		return hoststatus.Unavailable(source, "could not build request")
	}
	resp, err := http.DefaultClient.Do(req)
	if err != nil {
		return map[string]any{"available": false, "source": source, "reachable": false}
	}
	defer resp.Body.Close()
	b, _ := io.ReadAll(io.LimitReader(resp.Body, 4096))
	return map[string]any{
		"available":    true,
		"source":       source,
		"http_status":  resp.StatusCode,
		"body_excerpt": s.redactor.RedactBytes(b, 2048),
	}
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.Header().Set("X-Content-Type-Options", "nosniff")
	w.Header().Set("Cache-Control", "no-store")
	enc := json.NewEncoder(w)
	_ = enc.Encode(v)
}

var tokenRE = regexp.MustCompile(`^[A-Za-z0-9._:/?=&@ -]{1,120}$`)

func intParam(r *http.Request, name string, def, min, max int) int {
	s := strings.TrimSpace(r.URL.Query().Get(name))
	if s == "" {
		return def
	}
	n, err := strconv.Atoi(s)
	if err != nil || n < min || n > max {
		return def
	}
	return n
}

func enumParam(r *http.Request, name, def string, allowed []string) string {
	s := strings.ToUpper(strings.TrimSpace(r.URL.Query().Get(name)))
	for _, a := range allowed {
		if s == a {
			return s
		}
	}
	return def
}

func stringParam(r *http.Request, name string, max int) string {
	s := strings.TrimSpace(r.URL.Query().Get(name))
	if len(s) > max || !tokenRE.MatchString(s) {
		return ""
	}
	return s
}

func requestIDParam(r *http.Request) string {
	s := strings.TrimSpace(r.URL.Query().Get("request_id"))
	if len(s) > 80 || !regexp.MustCompile(`^[A-Za-z0-9._-]+$`).MatchString(s) {
		return ""
	}
	return s
}

func windowParam(r *http.Request, name string, def, max time.Duration) time.Duration {
	s := strings.ToLower(strings.TrimSpace(r.URL.Query().Get(name)))
	if s == "" {
		return def
	}
	switch s {
	case "15m":
		return 15 * time.Minute
	case "30m":
		return 30 * time.Minute
	case "1h":
		return time.Hour
	case "6h":
		return 6 * time.Hour
	case "24h":
		return 24 * time.Hour
	default:
		if d, err := time.ParseDuration(s); err == nil && d > 0 && d <= max {
			return d
		}
		return def
	}
}

func toInt(v any) int {
	switch n := v.(type) {
	case float64:
		return int(n)
	case int:
		return n
	default:
		return 0
	}
}

// NewHTTPServer applies bounded network timeouts.
func NewHTTPServer(addr string, handler http.Handler) *http.Server {
	return &http.Server{
		Addr:              addr,
		Handler:           handler,
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       10 * time.Second,
		WriteTimeout:      20 * time.Second,
		IdleTimeout:       30 * time.Second,
		MaxHeaderBytes:    16 * 1024,
	}
}

// ErrUnavailable is used by tests to describe a missing source.
var ErrUnavailable = errors.New("source unavailable")

// Describe is a small helper for consistent log messages without secrets.
func Describe(name string, err error) string {
	if err == nil {
		return name + ": ok"
	}
	return fmt.Sprintf("%s: %s", name, ErrUnavailable)
}
