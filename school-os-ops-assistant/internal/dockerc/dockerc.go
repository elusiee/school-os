// Package dockerc calls a filtered Docker API proxy. It never touches the
// Docker socket directly and never issues mutating requests. Only GET is used.
package dockerc

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"regexp"
	"time"
)

var idRE = regexp.MustCompile(`^[a-f0-9]{64}$`)

// Client calls a small, allowlisted subset of the Docker Engine API.
type Client struct {
	baseURL string
	http    *http.Client
	maxBody int
}

// New creates a client for the filtered proxy. The proxy is reachable only on
// a private Docker network that the AI-facing assistant is not attached to.
func New(baseURL string, timeout time.Duration) *Client {
	return &Client{baseURL: baseURL, http: &http.Client{Timeout: timeout}, maxBody: 256 * 1024}
}

// Container is a bounded view of one container.
type Container struct {
	ID           string `json:"id"`
	Name         string `json:"name"`
	Image        string `json:"image"`
	State        string `json:"state"`
	Status       string `json:"status"`
	RestartCount int    `json:"restart_count,omitempty"`
}

func (c *Client) Containers(ctx context.Context) ([]Container, error) {
	var raw []map[string]any
	if err := c.get(ctx, "/containers/json", url.Values{"all": {"1"}}, &raw); err != nil {
		return nil, err
	}
	out := make([]Container, 0, len(raw))
	for _, item := range raw {
		id, _ := item["Id"].(string)
		if !idRE.MatchString(id) {
			continue
		}
		name := ""
		if names, ok := item["Names"].([]any); ok && len(names) > 0 {
			name, _ = names[0].(string)
		}
		out = append(out, Container{
			ID: id, Name: trimName(name),
			Image:  stringValue(item["Image"]),
			State:  stringValue(item["State"]),
			Status: stringValue(item["Status"]),
		})
	}
	return out, nil
}

// Inspect adds restart count and bounded host config for one validated container ID.
func (c *Client) Inspect(ctx context.Context, id string) (map[string]any, error) {
	if !idRE.MatchString(id) {
		return nil, errors.New("invalid container id")
	}
	var raw map[string]any
	if err := c.get(ctx, "/containers/"+id+"/json", nil, &raw); err != nil {
		return nil, err
	}
	out := map[string]any{}
	if n, ok := raw["RestartCount"].(float64); ok {
		out["restart_count"] = int(n)
	}
	if s, ok := raw["State"].(map[string]any); ok {
		out["health"] = stringValue(s["Health"])
		out["started_at"] = stringValue(s["StartedAt"])
	}
	return out, nil
}

// Stats returns a bounded single sample (no streaming).
func (c *Client) Stats(ctx context.Context, id string) (map[string]any, error) {
	if !idRE.MatchString(id) {
		return nil, errors.New("invalid container id")
	}
	var raw map[string]any
	if err := c.get(ctx, "/containers/"+id+"/stats", url.Values{"stream": {"false"}}, &raw); err != nil {
		return nil, err
	}
	out := map[string]any{}
	if mem, ok := raw["memory_stats"].(map[string]any); ok {
		out["memory_usage_bytes"] = mem["usage"]
		out["memory_limit_bytes"] = mem["limit"]
	}
	if cpu, ok := raw["cpu_stats"].(map[string]any); ok {
		if usage, ok := cpu["cpu_usage"].(map[string]any); ok {
			out["cpu_total_usage"] = usage["total_usage"]
		}
		out["system_cpu_usage"] = cpu["system_cpu_usage"]
	}
	if networks, ok := raw["networks"].(map[string]any); ok {
		out["networks"] = networks
	}
	return out, nil
}

// DiskUsage reports Docker disk usage. It is not a host filesystem measurement.
func (c *Client) DiskUsage(ctx context.Context) (map[string]any, error) {
	var raw map[string]any
	if err := c.get(ctx, "/system/df", nil, &raw); err != nil {
		return nil, err
	}
	return map[string]any{
		"scope": "docker images, containers, volumes and build cache (not host filesystem)",
		"data":  raw,
	}, nil
}

func (c *Client) get(ctx context.Context, path string, q url.Values, dst any) error {
	u, err := url.Parse(c.baseURL + path)
	if err != nil {
		return errors.New("invalid proxy URL")
	}
	u.RawQuery = q.Encode()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if err != nil {
		return errors.New("could not build proxy request")
	}
	resp, err := c.http.Do(req)
	if err != nil {
		return errors.New("docker proxy unreachable")
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 2048))
		return fmt.Errorf("docker proxy returned status %d", resp.StatusCode)
	}
	dec := json.NewDecoder(io.LimitReader(resp.Body, int64(c.maxBody)))
	if err := dec.Decode(dst); err != nil {
		return errors.New("invalid docker proxy response")
	}
	return nil
}

func trimName(s string) string {
	for len(s) > 0 && s[0] == '/' {
		s = s[1:]
	}
	if len(s) > 120 {
		s = s[:120]
	}
	return s
}

func stringValue(v any) string {
	if s, ok := v.(string); ok {
		return s
	}
	return ""
}
