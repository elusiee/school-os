// Package sanitize normalizes untrusted WhatsApp text before any processing.
package sanitize

import "strings"

// Clean removes control characters, collapses whitespace and bounds length.
// It does not attempt to interpret or execute message content.
func Clean(text string, maxChars int) string {
	text = strings.ReplaceAll(text, "\x00", "")
	var b strings.Builder
	for _, r := range text {
		switch {
		case r == '\n' || r == '\t':
			b.WriteRune(' ')
		case r < 0x20 || r == 0x7f:
			continue
		default:
			b.WriteRune(r)
		}
	}
	out := strings.TrimSpace(b.String())
	if len(out) > maxChars {
		out = out[:maxChars]
	}
	return strings.TrimSpace(out)
}
