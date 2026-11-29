//go:build !whatsapp_whatsmeow

package whatsapp

import "errors"

// NewWhatsmeowTransport is unavailable in a build without the production tag.
// The Docker image always builds with -tags whatsapp_whatsmeow.
func NewWhatsmeowTransport(_, _ string) (Transport, error) {
	return nil, errors.New("build without whatsapp_whatsmeow tag: use the production Docker image or go build -tags whatsapp_whatsmeow")
}
