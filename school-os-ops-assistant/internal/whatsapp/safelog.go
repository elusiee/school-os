//go:build whatsapp_whatsmeow

package whatsapp

import (
	"log"

	waLog "go.mau.fi/whatsmeow/util/log"
)

// safeLogger is a deliberately narrow waLog.Logger adapter.
//
// It drops everything except a small allowlist of library format strings and
// never formats or forwards log arguments. QR payloads, pairing codes, phone
// numbers, JIDs, session keys and stack traces all appear inside those
// arguments, so they are discarded before reaching our own logger.
type safeLogger struct {
	out     *log.Logger
	allowed map[string]string
}

func newSafeLogger(out *log.Logger) waLog.Logger {
	return &safeLogger{
		out: out,
		allowed: map[string]string{
			"Initial connection failed but reconnecting in background (%v)":   "initial connection failed; background reconnect attempted",
			"Error reconnecting after autoreconnect sleep: %v":                "automatic reconnect failed",
			"Received stream end frame":                                       "stream end frame received",
			"Handler queue is full, message ordering is no longer guaranteed": "handler queue full",
			"Failed to decompress frame: %v":                                  "frame decompression failed",
			"Failed to decode node in frame: %v":                              "node decode failed",
			"Failed to send keepalive: %v":                                    "keepalive send failed",
			"Keepalive timed out":                                             "keepalive timed out",
			"Event handler panicked while handling a %T: %v\n%s":              "event handler panicked",
		},
	}
}

func (s *safeLogger) Sub(string) waLog.Logger { return s }

// Debugf is always dropped: qrchan.go logs the raw QR code at Debug level.
func (s *safeLogger) Debugf(string, ...any) {}

func (s *safeLogger) Infof(format string, args ...any)  { s.emit(format, args...) }
func (s *safeLogger) Warnf(format string, args ...any)  { s.emit(format, args...) }
func (s *safeLogger) Errorf(format string, args ...any) { s.emit(format, args...) }

func (s *safeLogger) emit(format string, _ ...any) {
	msg, ok := s.allowed[format]
	if !ok || s.out == nil {
		return
	}
	s.out.Printf("whatsapp: %s", msg)
}
