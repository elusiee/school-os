// Command ops-diagnostics is the restricted, read-only diagnostic service.
// It never holds a Docker socket directly and never talks to the LLM or WhatsApp.
package main

import (
	"context"
	"errors"
	"log"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"syscall"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/config"
	"github.com/elusiee/school-os-ops-assistant/internal/diagnosticsvc"
	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

func main() {
	logger := log.New(os.Stderr, "ops-diagnostics: ", log.LstdFlags|log.LUTC)
	cfg, err := config.LoadDiagnostics()
	if err != nil {
		logger.Fatalf("configuration error: %s", err)
	}
	redactor, err := redact.New(splitCSV(os.Getenv("OPS_REDACT_EXTRA_PATTERNS")), true, true)
	if err != nil {
		logger.Fatalf("redaction configuration error: %s", err)
	}
	proxyURL := strings.TrimSpace(os.Getenv("OPS_DOCKER_PROXY_URL"))
	if proxyURL == "" {
		proxyURL = "http://ops-socket-proxy:2375"
	}
	service := diagnosticsvc.New(cfg, redactor, splitCSV(os.Getenv("OPS_CONTAINER_ALLOWLIST")), proxyURL)
	server := diagnosticsvc.NewHTTPServer(cfg.ListenAddr, service.Handler())

	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()
	go func() {
		logger.Printf("diagnostics service listening on %s", cfg.ListenAddr)
		if err := server.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			logger.Printf("diagnostics service error: %s", err)
			stop()
		}
	}()
	<-ctx.Done()
	shutdownCtx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	_ = server.Shutdown(shutdownCtx)
	logger.Printf("diagnostics service stopped")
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
