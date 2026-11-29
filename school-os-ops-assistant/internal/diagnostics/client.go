// Package diagnostics is the HTTP client used by the AI-facing assistant.
// It can only call a fixed set of endpoints on the restricted diagnostics service.
package diagnostics

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"time"
)

// endpoints is the complete, closed set of endpoints the assistant may call.
// No caller-supplied path is ever used.
var endpoints = map[string]string{
	"server_status":      "/v1/server/status",
	"disk_status":        "/v1/disk/status",
	"memory_status":      "/v1/memory/status",
	"cpu_status":         "/v1/cpu/status",
	"container_status":   "/v1/containers/status",
	"container_metrics":  "/v1/containers/metrics",
	"backend_logs":       "/v1/backend/logs",
	"backend_log_search": "/v1/backend/logs",
	"backend_health":     "/v1/backend/health",
	"nginx_status":       "/v1/nginx/status",
	"network_checks":     "/v1/network/checks",
	"tailscale_status":   "/v1/tailscale/status",
}

// Client talks to the restricted diagnostics service over a private network.
type Client struct {
	baseURL string
	token   string
	http    *http.Client
	maxBody int
}

// New creates a diagnostics client with a fixed request body limit.
func New(baseURL, token string, timeout time.Duration) *Client {
	return &Client{
		baseURL: baseURL,
		token:   token,
		http:    &http.Client{Timeout: timeout},
		maxBody: 128 * 1024,
	}
}

// KnownTool reports whether tool is an allowed diagnostic function.
func KnownTool(tool string) bool {
	_, ok := endpoints[tool]
	return ok
}

// Fetch calls one allowlisted endpoint with validated query parameters.
func (c *Client) Fetch(ctx context.Context, tool string, q url.Values) ([]byte, error) {
	path, ok := endpoints[tool]
	if !ok {
		return nil, fmt.Errorf("tool %q is not allowlisted", tool)
	}
	u, err := url.Parse(c.baseURL + path)
	if err != nil {
		return nil, errors.New("invalid diagnostics URL")
	}
	u.RawQuery = q.Encode()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if err != nil {
		return nil, errors.New("could not build diagnostics request")
	}
	req.Header.Set("X-Ops-Token", c.token)
	resp, err := c.http.Do(req)
	if err != nil {
		return nil, errors.New("diagnostics service unreachable")
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
		return nil, fmt.Errorf("diagnostics service returned status %d", resp.StatusCode)
	}
	body, err := io.ReadAll(io.LimitReader(resp.Body, int64(c.maxBody)))
	if err != nil {
		return nil, errors.New("could not read diagnostics response")
	}
	return body, nil
}
