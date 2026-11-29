// Package whatsapp defines the narrow transport boundary used by the assistant.
// A mock implementation exists for local tests; production uses whatsmeow.
package whatsapp

import (
	"context"
	"errors"
	"sync"
)

// Incoming is the only message data the assistant ever sees.
type Incoming struct {
	From    string
	Chat    string
	Text    string
	IsGroup bool
	GroupID string
	ID      string
}

// Transport is deliberately small: receive text, send text, stop.
type Transport interface {
	Start(ctx context.Context, onMessage func(Incoming)) error
	Send(ctx context.Context, to, text string) error
	Close() error
}

// MockTransport is an in-memory transport for local tests. It never connects
// to WhatsApp and is not used by the production binary.
type MockTransport struct {
	mu       sync.Mutex
	inbound  chan Incoming
	sent     []struct{ To, Text string }
	startErr error
}

// NewMockTransport creates a test transport.
func NewMockTransport() *MockTransport {
	return &MockTransport{inbound: make(chan Incoming, 16)}
}

// Deliver injects a test message.
func (m *MockTransport) Deliver(in Incoming) { m.inbound <- in }

// Sent returns a copy of all sent replies.
func (m *MockTransport) Sent() []struct{ To, Text string } {
	m.mu.Lock()
	defer m.mu.Unlock()
	return append([]struct{ To, Text string }{}, m.sent...)
}

// Start implements Transport.
func (m *MockTransport) Start(ctx context.Context, onMessage func(Incoming)) error {
	if m.startErr != nil {
		return m.startErr
	}
	for {
		select {
		case in := <-m.inbound:
			onMessage(in)
		case <-ctx.Done():
			return nil
		}
	}
}

// Send implements Transport.
func (m *MockTransport) Send(_ context.Context, to, text string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.sent = append(m.sent, struct{ To, Text string }{To: to, Text: text})
	return nil
}

// Close implements Transport.
func (m *MockTransport) Close() error { return nil }

// ErrPairingRequired is returned when a pairing flow must be completed first.
var ErrPairingRequired = errors.New("whatsapp pairing required")
