// Command ops-assistant is the AI-facing WhatsApp process.
// It has no Docker socket, no host mounts and no access to School OS secrets.
package main

import (
	"context"
	"log"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/app"
	"github.com/elusiee/school-os-ops-assistant/internal/auth"
	"github.com/elusiee/school-os-ops-assistant/internal/capture"
	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/diagnostics"
	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
	"github.com/elusiee/school-os-ops-assistant/internal/llm"
	"github.com/elusiee/school-os-ops-assistant/internal/ratelimit"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
	"github.com/elusiee/school-os-ops-assistant/internal/whatsapp"
)

func main() {
	logger := log.New(os.Stderr, "ops-assistant: ", log.LstdFlags|log.LUTC)
	cfg, err := config.Load()
	if err != nil {
		logger.Fatalf("configuration error: %s", err)
	}
	redactor, err := redact.New(cfg.RedactExtraPatterns, cfg.RedactEmails, cfg.RedactPhones)
	if err != nil {
		logger.Fatalf("redaction configuration error: %s", err)
	}
	transport, err := whatsapp.NewWhatsmeowTransport(cfg.StateDir, cfg.PairingQRPath)
	if err != nil {
		logger.Fatalf("WhatsApp transport error: %s", err)
	}
	defer func() { _ = transport.Close() }()

	diagClient := diagnostics.New(cfg.DiagnosticsBaseURL, cfg.DiagnosticsToken, cfg.DiagnosticsTimeout)
	containers := splitCSV(envDefault("OPS_CONTAINER_ALLOWLIST", "school-mgt-backend,school-mgt-database,school-mgt-redis,school-mgt-clamav"))
	targets := targetIDs(os.Getenv("OPS_NETWORK_TARGETS"))
	disp := dispatcher.New(diagClient, redactor, containers, targets, 4, 24000, cfg.DiagnosticsTimeout, logger)

	llmClient := llm.New(cfg.LLMBaseURL, cfg.LLMAPIKey, cfg.LLMModel, cfg.LLMTimeout, cfg.LLMMaxOutputTokens, cfg.LLMTemperature)
	captures, err := capture.New(cfg.CaptureDir, cfg.CaptureRetentionDays, cfg.CaptureMaxCount, cfg.CaptureMaxBytes)
	if err != nil {
		logger.Fatalf("capture configuration error: %s", err)
	}
	application, err := app.New(app.Dependencies{
		Config:     cfg,
		Allowlist:  auth.New(cfg.AllowedNumbers, cfg.AllowedGroups),
		Limiter:    ratelimit.New(cfg.RatePerMinute, cfg.RatePerHour, time.Now),
		Dispatcher: disp,
		LLM:        llmClient,
		Captures:   captures,
		Redactor:   redactor,
		Transport:  transport,
		MaxTools:   4,
		Logger:     logger,
	})
	if err != nil {
		logger.Fatalf("application setup error: %s", err)
	}

	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()
	logger.Printf("assistant starting; waiting for WhatsApp connection")
	if err := application.Run(ctx); err != nil {
		logger.Printf("assistant stopped: %s", sanitize(err.Error()))
	}
	logger.Printf("assistant stopped")
}

func splitCSV(v string) []string {
	out := []string{}
	for _, p := range strings.Split(v, ",") {
		if p = strings.TrimSpace(p); p != "" {
			out = append(out, p)
		}
	}
	return out
}

func targetIDs(v string) []string {
	out := []string{}
	for _, part := range strings.Split(v, ",") {
		part = strings.TrimSpace(part)
		if i := strings.IndexByte(part, '='); i > 0 {
			out = append(out, strings.TrimSpace(part[:i]))
		}
	}
	return out
}

func envDefault(k, def string) string {
	if v := strings.TrimSpace(os.Getenv(k)); v != "" {
		return v
	}
	return def
}

func sanitize(s string) string {
	if len(s) > 160 {
		return s[:160]
	}
	return s
}
