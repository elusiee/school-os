// Package auth implements the WhatsApp authorization gate.
// Authorization is enforced before any diagnostic or LLM work is performed.
package auth

import "strings"

// Allowlist holds normalized, explicitly authorized phone numbers and group IDs.
type Allowlist struct {
	numbers map[string]struct{}
	groups  map[string]struct{}
}

// New builds an allowlist. Empty entries are ignored.
func New(numbers, groups []string) *Allowlist {
	a := &Allowlist{numbers: map[string]struct{}{}, groups: map[string]struct{}{}}
	for _, n := range numbers {
		if id := NormalizeNumber(n); id != "" {
			a.numbers[id] = struct{}{}
		}
	}
	for _, g := range groups {
		if id := NormalizeNumber(g); id != "" {
			a.groups[id] = struct{}{}
		}
	}
	return a
}

// NormalizeNumber reduces a WhatsApp JID or phone string to its digits.
// It deliberately strips "@s.whatsapp.net", "+", spaces and separators.
func NormalizeNumber(s string) string {
	s = strings.TrimSpace(s)
	if i := strings.IndexByte(s, '@'); i >= 0 {
		s = s[:i]
	}
	var b strings.Builder
	for _, r := range s {
		if r >= '0' && r <= '9' {
			b.WriteRune(r)
		}
	}
	return b.String()
}

// IsAllowed returns true only for explicitly authorized private chats.
// Group messages are denied unless BOTH the group and the sender are allowlisted.
func (a *Allowlist) IsAllowed(sender string, isGroup bool, groupID string) bool {
	senderID := NormalizeNumber(sender)
	if senderID == "" {
		return false
	}
	if _, ok := a.numbers[senderID]; !ok {
		return false
	}
	if !isGroup {
		return true
	}
	groupNormalized := NormalizeNumber(groupID)
	if groupNormalized == "" {
		return false
	}
	_, ok := a.groups[groupNormalized]
	return ok
}
