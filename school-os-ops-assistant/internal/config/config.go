// Package config loads and validates all assistant configuration from the environment.
// No credentials are ever hardcoded. Validation fails closed.
package config

import (
	"errors"
	"fmt"
	"net/url"
	"os"
	"strconv"
	"strings"
	"time"
)

// Config is the configuration of the AI-facing assistant process.
// This process has no Docker socket, no host mounts and no read access to
// School OS environment files, database volumes or secrets.
type Config struct {
	AllowedNumbers       []string
	AllowedGroups        []string
	RatePerMinute        int
	RatePerHour          int
	MaxConcurrent        int
	MaxInputChars        int
	DiagnosticsBaseURL   string
	DiagnosticsToken     string
	DiagnosticsTimeout   time.Duration
	LLMBaseURL           string
	LLMAPIKey            string
	LLMModel             string
	LLMTimeout           time.Duration
	LLMMaxOutputTokens   int
	LLMTemperature       float64
	MaxContextBytes      int
	MaxAnswerChars       int
	CaptureDir           string
	CaptureRetentionDays int
	CaptureMaxCount      int
	CaptureMaxBytes      int
	RedactEmails         bool
	RedactPhones         bool
	RedactExtraPatterns  []string
	StateDir             string
	PairingQRPath        string
}

// Load reads assistant configuration from the process environment.
func Load() (Config, error) {
	c := Config{
		AllowedNumbers:       csv(os.Getenv("OPS_ALLOWED_NUMBERS")),
		AllowedGroups:        csv(os.Getenv("OPS_ALLOWED_GROUPS")),
		RatePerMinute:        envInt("OPS_RATE_PER_MINUTE", 8),
		RatePerHour:          envInt("OPS_RATE_PER_HOUR", 40),
		MaxConcurrent:        envInt("OPS_MAX_CONCURRENT", 2),
		MaxInputChars:        envInt("OPS_MAX_INPUT_CHARS", 2000),
		DiagnosticsBaseURL:   strings.TrimRight(os.Getenv("OPS_DIAGNOSTICS_URL"), "/"),
		DiagnosticsToken:     os.Getenv("OPS_DIAGNOSTICS_TOKEN"),
		DiagnosticsTimeout:   envDuration("OPS_DIAGNOSTICS_TIMEOUT", 15*time.Second),
		LLMBaseURL:           strings.TrimRight(os.Getenv("OPS_LLM_BASE_URL"), "/"),
		LLMAPIKey:            os.Getenv("OPS_LLM_API_KEY"),
		LLMModel:             os.Getenv("OPS_LLM_MODEL"),
		LLMTimeout:           envDuration("OPS_LLM_TIMEOUT", 30*time.Second),
		LLMMaxOutputTokens:   envInt("OPS_LLM_MAX_OUTPUT_TOKENS", 800),
		LLMTemperature:       envFloat("OPS_LLM_TEMPERATURE", 0.2),
		MaxContextBytes:      envInt("OPS_MAX_CONTEXT_BYTES", 48000),
		MaxAnswerChars:       envInt("OPS_MAX_ANSWER_CHARS", 3500),
		CaptureDir:           envString("OPS_CAPTURE_DIR", "./captures"),
		CaptureRetentionDays: envInt("OPS_CAPTURE_RETENTION_DAYS", 7),
		CaptureMaxCount:      envInt("OPS_CAPTURE_MAX_COUNT", 20),
		CaptureMaxBytes:      envInt("OPS_CAPTURE_MAX_BYTES", 2*1024*1024),
		RedactEmails:         envBool("OPS_REDACT_EMAILS", true),
		RedactPhones:         envBool("OPS_REDACT_PHONES", true),
		RedactExtraPatterns:  csv(os.Getenv("OPS_REDACT_EXTRA_PATTERNS")),
		StateDir:             envString("OPS_STATE_DIR", "./state"),
		PairingQRPath:        envString("OPS_PAIRING_QR_PATH", ""),
	}
	if c.PairingQRPath == "" {
		c.PairingQRPath = c.StateDir + "/pairing-qr.txt"
	}
	return c, c.Validate()
}

// Validate rejects unsafe or incomplete configurations.
func (c Config) Validate() error {
	if len(c.AllowedNumbers) == 0 {
		return errors.New("OPS_ALLOWED_NUMBERS must contain at least one authorized number")
	}
	if c.RatePerMinute <= 0 || c.RatePerHour <= 0 || c.MaxConcurrent <= 0 {
		return errors.New("rate limit and concurrency settings must be positive")
	}
	if c.MaxInputChars < 32 || c.MaxInputChars > 20000 {
		return errors.New("OPS_MAX_INPUT_CHARS must be between 32 and 20000")
	}
	if err := validateURL(c.DiagnosticsBaseURL, "OPS_DIAGNOSTICS_URL"); err != nil {
		return err
	}
	if len(c.DiagnosticsToken) < 16 {
		return errors.New("OPS_DIAGNOSTICS_TOKEN must be at least 16 characters")
	}
	if err := validateURL(c.LLMBaseURL, "OPS_LLM_BASE_URL"); err != nil {
		return err
	}
	if c.LLMAPIKey == "" || c.LLMModel == "" {
		return errors.New("OPS_LLM_API_KEY and OPS_LLM_MODEL are required")
	}
	if c.LLMTimeout <= 0 || c.DiagnosticsTimeout <= 0 {
		return errors.New("timeouts must be positive")
	}
	if c.LLMMaxOutputTokens <= 0 || c.LLMMaxOutputTokens > 4000 {
		return errors.New("OPS_LLM_MAX_OUTPUT_TOKENS must be between 1 and 4000")
	}
	if c.MaxContextBytes < 2000 || c.MaxContextBytes > 200000 {
		return errors.New("OPS_MAX_CONTEXT_BYTES must be between 2000 and 200000")
	}
	if c.MaxAnswerChars < 200 || c.MaxAnswerChars > 4096 {
		return errors.New("OPS_MAX_ANSWER_CHARS must be between 200 and 4096")
	}
	if c.CaptureDir == "" || c.CaptureMaxCount <= 0 || c.CaptureMaxBytes <= 0 || c.CaptureRetentionDays <= 0 {
		return errors.New("capture settings must be positive and OPS_CAPTURE_DIR required")
	}
	return nil
}

func validateURL(raw, name string) error {
	u, err := url.Parse(raw)
	if err != nil || u.Host == "" || (u.Scheme != "http" && u.Scheme != "https") {
		return fmt.Errorf("%s must be an absolute http(s) URL", name)
	}
	return nil
}

func csv(v string) []string {
	parts := strings.Split(v, ",")
	out := make([]string, 0, len(parts))
	for _, p := range parts {
		if p = strings.TrimSpace(p); p != "" {
			out = append(out, p)
		}
	}
	return out
}

func envString(k, def string) string {
	if v := strings.TrimSpace(os.Getenv(k)); v != "" {
		return v
	}
	return def
}

func envInt(k string, def int) int {
	v := os.Getenv(k)
	if v == "" {
		return def
	}
	n, err := strconv.Atoi(strings.TrimSpace(v))
	if err != nil {
		return def
	}
	return n
}

func envFloat(k string, def float64) float64 {
	v := os.Getenv(k)
	if v == "" {
		return def
	}
	f, err := strconv.ParseFloat(strings.TrimSpace(v), 64)
	if err != nil {
		return def
	}
	return f
}

func envBool(k string, def bool) bool {
	v := strings.ToLower(strings.TrimSpace(os.Getenv(k)))
	if v == "" {
		return def
	}
	b, err := strconv.ParseBool(v)
	if err != nil {
		return def
	}
	return b
}

func envDuration(k string, def time.Duration) time.Duration {
	v := os.Getenv(k)
	if v == "" {
		return def
	}
	d, err := time.ParseDuration(strings.TrimSpace(v))
	if err != nil {
		return def
	}
	return d
}
