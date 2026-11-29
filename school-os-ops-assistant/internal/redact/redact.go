// Package redact is a best-effort, configurable secret-removal layer.
// It runs before any log excerpt is sent to the LLM and before capture storage.
// Redaction is never considered perfect: only bounded excerpts are forwarded.
package redact

import (
	"regexp"
	"strings"
)

type rule struct {
	re   *regexp.Regexp
	repl string
}

// Redactor applies fixed secret-detection patterns plus operator-supplied regexes.
type Redactor struct {
	rules []rule
}

// New compiles the built-in rules and any extra operator-provided patterns.
// An invalid extra pattern is a startup error (fail closed).
func New(extra []string, redactEmails, redactPhones bool) (*Redactor, error) {
	builtin := []struct {
		pattern string
		repl    string
	}{
		{`eyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}`, `[REDACTED_JWT]`},
		// Optional quotes are important: structured JSONL logs carry keys as
		// "password": "..." and would otherwise bypass redaction.
		{`(?i)["']?(?:authorization|proxy-authorization)["']?\s*[:=]\s*["']?(?:bearer|basic)?\s*[A-Za-z0-9._~+/\-]{8,}=*`, `[REDACTED_AUTHORIZATION]`},
		{`(?i)\bbearer\s+[A-Za-z0-9._~+/\-]{8,}=*`, `[REDACTED_BEARER]`},
		{`(?i)["']?(?:cookie|set-cookie)["']?\s*:\s*["']?[^\r\n"']{1,1000}`, `[REDACTED_COOKIE]`},
		{`(?i)["']?\b(password|passwd|pwd|secret|token|api[_-]?key|apikey|access[_-]?key|client[_-]?secret|private[_-]?key)\b["']?\s*[:=]\s*["']?([^\s"',;&}\]]{1,200})`, `${1}=[REDACTED]`},
		{`(?i)\b(postgres(?:ql)?|mysql|mariadb|mongodb(?:\+srv)?|redis|amqp)(\+[a-z0-9]+)?://[^\s:@/]+:[^\s@/]+@`, `${1}${2}://[REDACTED_CREDENTIALS]@`},
		// RE2 caps bounded repeats at 1000; the input is already byte-bounded,
		// so a non-greedy unbounded match is safe here.
		{`-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----[\s\S]*?-----END (?:[A-Z ]+ )?PRIVATE KEY-----`, `[REDACTED_PRIVATE_KEY]`},
		{`\b(?:\d[ -]?){13,19}\b`, `[REDACTED_NUMBER]`},
	}
	if redactEmails {
		builtin = append(builtin, struct{ pattern, repl string }{
			`[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}`, `[REDACTED_EMAIL]`,
		})
	}
	if redactPhones {
		builtin = append(builtin, struct{ pattern, repl string }{
			`\b(?:\+?\d[\d -]{8,}\d)\b`, `[REDACTED_PHONE]`,
		})
	}

	r := &Redactor{rules: make([]rule, 0, len(builtin)+len(extra))}
	for _, b := range builtin {
		r.rules = append(r.rules, rule{re: regexp.MustCompile(b.pattern), repl: b.repl})
	}
	for _, p := range extra {
		p = strings.TrimSpace(p)
		if p == "" {
			continue
		}
		re, err := regexp.Compile(p)
		if err != nil {
			return nil, err
		}
		r.rules = append(r.rules, rule{re: re, repl: `[REDACTED_CUSTOM]`})
	}
	return r, nil
}

// Redact applies all rules to a bounded string.
func (r *Redactor) Redact(s string) string {
	if r == nil {
		return `[REDACTION_UNAVAILABLE]`
	}
	for _, rule := range r.rules {
		s = rule.re.ReplaceAllString(s, rule.repl)
	}
	return s
}

// RedactBytes truncates to maxBytes before redacting.
func (r *Redactor) RedactBytes(b []byte, maxBytes int) string {
	if maxBytes > 0 && len(b) > maxBytes {
		b = b[:maxBytes]
	}
	return r.Redact(string(b))
}
