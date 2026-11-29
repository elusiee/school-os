// Package app wires authorization, rate limiting, diagnostics, capture and the
// hosted LLM into one bounded request pipeline.
package app

import (
	"context"
	"errors"
	"log"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/elusiee/school-os-ops-assistant/internal/auth"
	"github.com/elusiee/school-os-ops-assistant/internal/capture"
	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
	"github.com/elusiee/school-os-ops-assistant/internal/intent"
	"github.com/elusiee/school-os-ops-assistant/internal/llm"
	"github.com/elusiee/school-os-ops-assistant/internal/ratelimit"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
	"github.com/elusiee/school-os-ops-assistant/internal/response"
	"github.com/elusiee/school-os-ops-assistant/internal/sanitize"
	"github.com/elusiee/school-os-ops-assistant/internal/whatsapp"
)

// App is the message-processing pipeline.
type App struct {
	cfg        config.Config
	allow      *auth.Allowlist
	limiter    *ratelimit.Limiter
	dispatcher *dispatcher.Dispatcher
	llm        *llm.Client
	captures   *capture.Manager
	redactor   *redact.Redactor
	transport  whatsapp.Transport
	semaphore  chan struct{}
	maxTools   int
	logger     *log.Logger
}

// Dependencies groups the collaborators required by App.
type Dependencies struct {
	Config     config.Config
	Allowlist  *auth.Allowlist
	Limiter    *ratelimit.Limiter
	Dispatcher *dispatcher.Dispatcher
	LLM        *llm.Client
	Captures   *capture.Manager
	Redactor   *redact.Redactor
	Transport  whatsapp.Transport
	MaxTools   int
	Logger     *log.Logger
}

// New creates the application pipeline.
func New(d Dependencies) (*App, error) {
	if d.Config.MaxConcurrent <= 0 || d.Transport == nil || d.Dispatcher == nil || d.Allowlist == nil {
		return nil, errInvalidDependencies
	}
	logger := d.Logger
	if logger == nil {
		logger = log.Default()
	}
	if d.Captures != nil {
		_ = d.Captures.Cleanup()
	}
	return &App{
		cfg: d.Config, allow: d.Allowlist, limiter: d.Limiter,
		dispatcher: d.Dispatcher, llm: d.LLM, captures: d.Captures,
		redactor: d.Redactor, transport: d.Transport,
		semaphore: make(chan struct{}, d.Config.MaxConcurrent),
		maxTools:  d.MaxTools, logger: logger,
	}, nil
}

// Run starts the WhatsApp transport and blocks until shutdown or error.
func (a *App) Run(ctx context.Context) error {
	return a.transport.Start(ctx, func(in whatsapp.Incoming) { a.Handle(ctx, in) })
}

// Handle processes one inbound message. Authorization is the first check.
func (a *App) Handle(ctx context.Context, in whatsapp.Incoming) {
	a.logger.Printf("incoming message received")
	// Groups are denied before any work is done unless explicitly allowlisted.
	if !a.allow.IsAllowed(in.From, in.IsGroup, in.GroupID) {
		a.logger.Printf("message rejected by authorization")
		return
	}
	a.logger.Printf("message accepted by authorization")
	key := auth.NormalizeNumber(in.From)
	if !a.limiter.Allow(key) {
		a.logger.Printf("message rate limited")
		_ = a.send(ctx, in.Chat, "Rate limit reached. Please try again shortly.")
		return
	}
	select {
	case a.semaphore <- struct{}{}:
		defer func() { <-a.semaphore }()
	case <-time.After(5 * time.Second):
		a.logger.Printf("message skipped: concurrency limit timeout")
		_ = a.send(ctx, in.Chat, "The assistant is busy. Please try again shortly.")
		return
	}

	text := sanitize.Clean(in.Text, a.cfg.MaxInputChars)
	if text == "" {
		a.logger.Printf("message skipped: empty after sanitization")
		return
	}
	plan := intent.Classify(text, a.maxTools)
	a.logger.Printf("intent classified: tools=%d capture=%t selected=[%s]",
		len(plan.Requests), plan.Capture, toolNames(plan.Requests))
	evidence := a.dispatcher.ExecuteAll(ctx, plan.Requests)

	system, userPrompt, buildMeta := response.Build(text, evidence, a.cfg.MaxContextBytes)
	a.logger.Printf("prompt constructed: bytes=%d fallback=%t truncated=%t",
		len(userPrompt), buildMeta.Fallback, buildMeta.Truncated)
	a.logger.Printf("llm request started")
	started := time.Now()
	answer, err := a.llm.Complete(ctx, system, userPrompt)
	if err != nil {
		status, category, providerMessage := llmFailureDetails(err)
		a.logger.Printf("llm request failed: status=%d category=%s provider_error=%q elapsed=%s",
			status, category, providerMessage, time.Since(started))
		answer = response.Fallback(evidence)
	} else {
		a.logger.Printf("llm request completed: chars=%d elapsed=%s", len(answer), time.Since(started))
	}

	captureID := ""
	if plan.Capture && a.captures != nil {
		summary := truncateUTF8Bytes(answer, 400)
		id, err := a.captures.Save(capture.Payload{
			Question: text,
			Evidence: evidence,
			Summary:  a.redactor.Redact(summary),
		})
		if err != nil {
			a.logger.Printf("capture save failed")
		} else {
			captureID = id
		}
	}

	final := response.Format(answer, evidence, captureID, a.cfg.MaxAnswerChars)
	final = a.redactor.Redact(final)
	_ = a.send(ctx, in.Chat, final)
}

func (a *App) send(ctx context.Context, to, text string) error {
	sendCtx, cancel := context.WithTimeout(ctx, 25*time.Second)
	defer cancel()
	if err := a.transport.Send(sendCtx, to, text); err != nil {
		a.logger.Printf("reply delivery failed")
		return err
	}
	a.logger.Printf("reply delivered")
	return nil
}

// truncateUTF8Bytes bounds a string by bytes without splitting a UTF-8 rune.
func truncateUTF8Bytes(s string, maxBytes int) string {
	if len(s) <= maxBytes {
		return s
	}
	var b strings.Builder
	used := 0
	for _, r := range s {
		n := utf8.RuneLen(r)
		if n < 0 {
			n = 1
		}
		if used+n > maxBytes {
			break
		}
		b.WriteRune(r)
		used += n
	}
	return b.String()
}

// toolNames returns only allowlisted tool identifiers for operational logs.
func toolNames(reqs []dispatcher.Request) string {
	names := make([]string, 0, len(reqs))
	for _, r := range reqs {
		names = append(names, r.Tool)
	}
	return strings.Join(names, ",")
}

// llmFailureDetails extracts safe, bounded fields for operational logging.
// The raw error, prompt, evidence and API key are never logged.
func llmFailureDetails(err error) (int, string, string) {
	var apiErr *llm.APIError
	if errors.As(err, &apiErr) {
		return apiErr.StatusCode, apiErr.Category, apiErr.ProviderMessage
	}
	msg := err.Error()
	category := "unknown"
	switch {
	case strings.Contains(msg, "timed out"), strings.Contains(msg, "unreachable"):
		category = "transport"
	case strings.Contains(msg, "malformed"), strings.Contains(msg, "empty"),
		strings.Contains(msg, "encode"), strings.Contains(msg, "limit"):
		category = "response"
	}
	return 0, category, "no provider error detail"
}

type invalidDependencyError struct{}

func (invalidDependencyError) Error() string { return "invalid application dependencies" }

var errInvalidDependencies = invalidDependencyError{}
