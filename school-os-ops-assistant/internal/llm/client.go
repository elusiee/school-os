// Package llm is a small, provider-agnostic hosted Chat Completions client.
// The LLM only explains already-collected evidence; it never executes tools.
package llm

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"regexp"
	"strings"
	"time"
)

// APIError carries a bounded, sanitized provider failure. It never contains
// the API key, the request body, the prompt or diagnostic evidence.
type APIError struct {
	StatusCode      int
	Category        string
	ProviderMessage string
}

func (e *APIError) Error() string {
	return fmt.Sprintf("llm api status %d (%s): %s", e.StatusCode, e.Category, e.ProviderMessage)
}

var providerSecretRE = regexp.MustCompile(`(?i)(gsk_|sk-)[A-Za-z0-9_-]{8,}`)

// Client calls an OpenAI-compatible hosted API with bounded request/response sizes.
type Client struct {
	baseURL     string
	apiKey      string
	model       string
	temperature float64
	maxTokens   int
	http        *http.Client
	maxResp     int
}

// New creates an LLM client. Configuration is always supplied by the environment.
func New(baseURL, apiKey, model string, timeout time.Duration, maxTokens int, temperature float64) *Client {
	return &Client{
		baseURL:     strings.TrimRight(baseURL, "/"),
		apiKey:      apiKey,
		model:       model,
		temperature: temperature,
		maxTokens:   maxTokens,
		http:        &http.Client{Timeout: timeout},
		maxResp:     128 * 1024,
	}
}

type chatMessage struct {
	Role    string `json:"role"`
	Content string `json:"content"`
}

type chatRequest struct {
	Model       string        `json:"model"`
	Messages    []chatMessage `json:"messages"`
	MaxTokens   int           `json:"max_tokens"`
	Temperature float64       `json:"temperature"`
	Stream      bool          `json:"stream"`
}

type chatResponse struct {
	Choices []struct {
		Message struct {
			Content string `json:"content"`
		} `json:"message"`
	} `json:"choices"`
}

// Complete performs exactly one API call and returns the model text.
func (c *Client) Complete(ctx context.Context, system, user string) (string, error) {
	body, err := json.Marshal(chatRequest{
		Model: c.model,
		Messages: []chatMessage{
			{Role: "system", Content: system},
			{Role: "user", Content: user},
		},
		MaxTokens:   c.maxTokens,
		Temperature: c.temperature,
		Stream:      false,
	})
	if err != nil {
		return "", errors.New("could not encode LLM request")
	}
	if len(body) > 200000 {
		return "", errors.New("LLM request exceeds local context limit")
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.baseURL+"/chat/completions", bytes.NewReader(body))
	if err != nil {
		return "", errors.New("could not build LLM request")
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("Authorization", "Bearer "+c.apiKey)
	resp, err := c.http.Do(req)
	if err != nil {
		return "", errors.New("LLM API unreachable or timed out")
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		raw, _ := io.ReadAll(io.LimitReader(resp.Body, 4096))
		return "", &APIError{
			StatusCode:      resp.StatusCode,
			Category:        errorCategory(resp.StatusCode),
			ProviderMessage: sanitizeProviderMessage(raw),
		}
	}
	raw, err := io.ReadAll(io.LimitReader(resp.Body, int64(c.maxResp)))
	if err != nil {
		return "", errors.New("could not read LLM response")
	}
	var out chatResponse
	if err := json.Unmarshal(raw, &out); err != nil {
		return "", errors.New("malformed LLM response")
	}
	if len(out.Choices) == 0 || strings.TrimSpace(out.Choices[0].Message.Content) == "" {
		return "", errors.New("empty LLM response")
	}
	return strings.TrimSpace(out.Choices[0].Message.Content), nil
}

func errorCategory(status int) string {
	switch {
	case status == http.StatusUnauthorized || status == http.StatusForbidden:
		return "auth"
	case status == http.StatusNotFound:
		return "not_found"
	case status == http.StatusRequestEntityTooLarge:
		return "context_limit"
	case status == http.StatusTooManyRequests:
		return "rate_limited"
	case status >= 500:
		return "provider"
	default:
		return "bad_request"
	}
}

// sanitizeProviderMessage extracts only the provider's error *type*, not its
// free-form message. Provider messages can echo submitted prompts or keys, so
// they are never logged. The type is a bounded classification such as
// "invalid_request_error" and is safe for operational logging.
func sanitizeProviderMessage(body []byte) string {
	var parsed struct {
		Error struct {
			Type string `json:"type"`
		} `json:"error"`
	}
	msg := ""
	if err := json.Unmarshal(body, &parsed); err == nil {
		msg = providerSecretRE.ReplaceAllString(strings.TrimSpace(parsed.Error.Type), "[REDACTED]")
	}
	if msg == "" {
		return "provider error"
	}
	msg = strings.Map(func(r rune) rune {
		switch {
		case r == '\n' || r == '\r' || r == '\t':
			return ' '
		case r < 0x20 || r == 0x7f:
			return -1
		default:
			return r
		}
	}, msg)
	runes := []rune(msg)
	if len(runes) > 80 {
		return string(runes[:80]) + "..."
	}
	return msg
}
