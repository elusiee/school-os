package llm

import (
	"context"
	"errors"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestCompleteSuccess(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Header.Get("Authorization") != "Bearer test-key" {
			t.Error("missing API key header")
		}
		_, _ = w.Write([]byte(`{"choices":[{"message":{"content":"Observed evidence: none"}}]}`))
	}))
	defer srv.Close()
	c := New(srv.URL, "test-key", "test-model", time.Second, 100, 0.2)
	got, err := c.Complete(context.Background(), "system", "user")
	if err != nil || got != "Observed evidence: none" {
		t.Fatalf("unexpected result %q, %v", got, err)
	}
}

func TestGroqBaseURLAppendsChatCompletions(t *testing.T) {
	for _, base := range []string{"/openai/v1", "/openai/v1/"} {
		srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			if r.URL.Path != "/openai/v1/chat/completions" {
				t.Errorf("unexpected path %q", r.URL.Path)
			}
			_, _ = w.Write([]byte(`{"choices":[{"message":{"content":"ok"}}]}`))
		}))
		c := New(srv.URL+base, "test-key", "test-model", time.Second, 100, 0.2)
		if _, err := c.Complete(context.Background(), "system", "user"); err != nil {
			t.Fatalf("request failed: %v", err)
		}
		srv.Close()
	}
}

func TestApiFailureIsGracefulAndDoesNotLeakKey(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusInternalServerError)
		_, _ = w.Write([]byte(`{"error":{"message":"internal detail for gsk_SUPERSECRETKEY12345"}}`))
	}))
	defer srv.Close()
	c := New(srv.URL, "test-key", "test-model", time.Second, 100, 0.2)
	_, err := c.Complete(context.Background(), "system", "user")
	if err == nil {
		t.Fatal("expected error")
	}
	if strings.Contains(err.Error(), "gsk_SUPERSECRETKEY12345") {
		t.Fatalf("error leaked key: %v", err)
	}
	var apiErr *APIError
	if !errors.As(err, &apiErr) {
		t.Fatalf("expected APIError, got %T", err)
	}
	if apiErr.StatusCode != http.StatusInternalServerError || apiErr.Category != "provider" {
		t.Fatalf("unexpected APIError: %+v", apiErr)
	}
	if strings.Contains(apiErr.ProviderMessage, "internal detail") {
		t.Fatalf("free-form provider message was not discarded: %q", apiErr.ProviderMessage)
	}
}

func TestProviderErrorIsSafelyTyped(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNotFound)
		_, _ = w.Write([]byte(`{"error":{"message":"The model ` + "`bad-model`" + ` does not exist. Prompt was SECRETPROMPTMARKER","type":"invalid_request_error"}}`))
	}))
	defer srv.Close()
	c := New(srv.URL, "test-key", "bad-model", time.Second, 100, 0.2)
	_, err := c.Complete(context.Background(), "system", "SECRETPROMPTMARKER")
	if err == nil {
		t.Fatal("expected error")
	}
	var apiErr *APIError
	if !errors.As(err, &apiErr) {
		t.Fatalf("expected APIError, got %T", err)
	}
	if apiErr.StatusCode != http.StatusNotFound || apiErr.Category != "not_found" {
		t.Fatalf("unexpected APIError: %+v", apiErr)
	}
	if strings.Contains(err.Error(), "SECRETPROMPTMARKER") || strings.Contains(apiErr.ProviderMessage, "SECRETPROMPTMARKER") {
		t.Fatalf("prompt leaked into error: %v", err)
	}
	if !strings.Contains(apiErr.ProviderMessage, "invalid_request_error") {
		t.Fatalf("provider error type not preserved: %q", apiErr.ProviderMessage)
	}
}

func TestRequestTimeout(t *testing.T) {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		// Bounded so httptest.Server.Close() cannot hang on this connection.
		select {
		case <-time.After(500 * time.Millisecond):
		case <-r.Context().Done():
		}
	}))
	defer srv.Close()
	c := New(srv.URL, "test-key", "test-model", 5*time.Second, 100, 0.2)
	ctx, cancel := context.WithTimeout(context.Background(), 100*time.Millisecond)
	defer cancel()
	start := time.Now()
	_, err := c.Complete(ctx, "system", "user")
	if err == nil || time.Since(start) > 2*time.Second {
		t.Fatalf("timeout not respected: %v", err)
	}
}
