package config

import (
	"errors"
	"fmt"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"time"
)

// DiagnosticsConfig configures the restricted diagnostics service.
// This service is deliberately boring: fixed endpoints, fixed file paths,
// no shell, no LLM, no WhatsApp, no write operations.
type DiagnosticsConfig struct {
	ListenAddr       string
	Token            string
	LogDir           string
	MaxLogLines      int
	MaxLogBytes      int
	MaxWindow        time.Duration
	MaxSearchResults int
	HostProcDir      string
	HostSysDir       string
	BackendHealthURL string
	NginxStatusURL   string
	NetworkTargets   map[string]string
	TailscaleIface   string
	RequestTimeout   time.Duration
}

// LoadDiagnostics reads diagnostics configuration from the environment.
func LoadDiagnostics() (DiagnosticsConfig, error) {
	c := DiagnosticsConfig{
		ListenAddr:       envString("OPS_DIAG_LISTEN", "127.0.0.1:8081"),
		Token:            os.Getenv("OPS_DIAGNOSTICS_TOKEN"),
		LogDir:           envString("OPS_LOG_DIR", "/var/log/school-os"),
		MaxLogLines:      envInt("OPS_MAX_LOG_LINES", 500),
		MaxLogBytes:      envInt("OPS_MAX_LOG_BYTES", 65536),
		MaxWindow:        envDuration("OPS_MAX_LOG_WINDOW", 24*time.Hour),
		MaxSearchResults: envInt("OPS_MAX_SEARCH_RESULTS", 100),
		HostProcDir:      envString("OPS_HOST_PROC_DIR", "/host/proc"),
		HostSysDir:       envString("OPS_HOST_SYS_DIR", "/host/sys"),
		BackendHealthURL: strings.TrimSpace(os.Getenv("OPS_BACKEND_HEALTH_URL")),
		NginxStatusURL:   strings.TrimSpace(os.Getenv("OPS_NGINX_STATUS_URL")),
		NetworkTargets:   parseTargets(os.Getenv("OPS_NETWORK_TARGETS")),
		TailscaleIface:   envString("OPS_TAILSCALE_IFACE", "tailscale0"),
		RequestTimeout:   envDuration("OPS_DIAG_REQUEST_TIMEOUT", 5*time.Second),
	}
	return c, c.Validate()
}

// Validate fails closed when required safety settings are missing or invalid.
func (c DiagnosticsConfig) Validate() error {
	if len(c.Token) < 16 {
		return errors.New("OPS_DIAGNOSTICS_TOKEN must be at least 16 characters")
	}
	if c.LogDir == "" || !filepath.IsAbs(c.LogDir) {
		return errors.New("OPS_LOG_DIR must be an absolute path")
	}
	if c.MaxLogLines <= 0 || c.MaxLogLines > 2000 {
		return errors.New("OPS_MAX_LOG_LINES must be between 1 and 2000")
	}
	if c.MaxLogBytes <= 0 || c.MaxLogBytes > 1024*1024 {
		return errors.New("OPS_MAX_LOG_BYTES must be between 1 and 1048576")
	}
	if c.MaxWindow <= 0 || c.MaxWindow > 24*time.Hour {
		return errors.New("OPS_MAX_LOG_WINDOW must be positive and at most 24h")
	}
	if c.MaxSearchResults <= 0 || c.MaxSearchResults > 500 {
		return errors.New("OPS_MAX_SEARCH_RESULTS must be between 1 and 500")
	}
	if c.RequestTimeout <= 0 || c.RequestTimeout > 30*time.Second {
		return errors.New("OPS_DIAG_REQUEST_TIMEOUT must be between 0 and 30s")
	}
	if c.BackendHealthURL != "" {
		if err := validateURL(c.BackendHealthURL, "OPS_BACKEND_HEALTH_URL"); err != nil {
			return err
		}
	}
	if c.NginxStatusURL != "" {
		if err := validateURL(c.NginxStatusURL, "OPS_NGINX_STATUS_URL"); err != nil {
			return err
		}
	}
	for name, target := range c.NetworkTargets {
		if name == "" || strings.ContainsAny(name, "/: \t\r\n") {
			return fmt.Errorf("invalid network target id %q", name)
		}
		if target == "" || strings.ContainsAny(target, "/ \t\r\n") {
			return fmt.Errorf("invalid network target %q", target)
		}
	}
	if c.TailscaleIface == "" || strings.ContainsAny(c.TailscaleIface, "/. \t\r\n") {
		return errors.New("OPS_TAILSCALE_IFACE must be a plain interface name")
	}
	return nil
}

// parseTargets accepts "id=host:port,id2=host:port" from operator configuration.
func parseTargets(v string) map[string]string {
	out := map[string]string{}
	for _, part := range strings.Split(v, ",") {
		part = strings.TrimSpace(part)
		if part == "" {
			continue
		}
		kv := strings.SplitN(part, "=", 2)
		if len(kv) != 2 {
			continue
		}
		k, val := strings.TrimSpace(kv[0]), strings.TrimSpace(kv[1])
		if k != "" && val != "" {
			out[k] = val
		}
	}
	return out
}

// HealthURLAvailable reports whether the operator explicitly authorized a health URL.
func (c DiagnosticsConfig) HealthURLAvailable() bool { return c.BackendHealthURL != "" }

// ParseHealthURL returns the validated health URL or an error.
func (c DiagnosticsConfig) ParseHealthURL() (*url.URL, error) {
	return url.Parse(c.BackendHealthURL)
}
