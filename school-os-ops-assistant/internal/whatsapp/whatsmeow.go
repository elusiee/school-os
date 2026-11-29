//go:build whatsapp_whatsmeow

package whatsapp

import (
	"context"
	"errors"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/store"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	"google.golang.org/protobuf/proto"
	// Registers the pure-Go "sqlite" driver required by sqlstore.New.
	_ "modernc.org/sqlite"
)

const connectTimeout = 45 * time.Second
const connectAbortGrace = 2 * time.Second
const versionFetchTimeout = 10 * time.Second

// Errors returned by the version refresh are deliberately generic. The
// upstream GetLatestVersion error can contain the raw server response body,
// which must never reach application logs.
var (
	errVersionFetchFailed = errors.New("whatsapp web version fetch failed; connection not attempted")
	errVersionInvalid     = errors.New("whatsapp web version response invalid; connection not attempted")
	errVersionCanceled    = errors.New("whatsapp web version refresh cancelled; connection not attempted")
)

// WhatsmeowTransport is the production WhatsApp integration.
// It uses the open-source whatsmeow (MPL-2.0) multi-device WebSocket library.
// No browser, no Chromium, no QR payload in logs and no unsolicited messages.
type WhatsmeowTransport struct {
	client        *whatsmeow.Client
	store         *sqlstore.Container
	qrPath        string
	versionClient *http.Client
	mu            sync.Mutex
}

// NewWhatsmeowTransport builds a persistent session store and client.
func NewWhatsmeowTransport(stateDir, qrPath string) (Transport, error) {
	if stateDir == "" || qrPath == "" {
		return nil, errors.New("state directory and QR output path are required")
	}
	if err := os.MkdirAll(stateDir, 0700); err != nil {
		return nil, err
	}
	dsn := "file:" + filepath.ToSlash(filepath.Join(stateDir, "whatsapp.db")) + "?_pragma=foreign_keys(1)&_pragma=journal_mode(WAL)&_pragma=busy_timeout(5000)"
	store, err := sqlstore.New(context.Background(), "sqlite", dsn, newSafeLogger(log.Default()))
	if err != nil {
		return nil, err
	}
	device, err := store.GetFirstDevice(context.Background())
	if err != nil {
		return nil, err
	}
	client := whatsmeow.NewClient(device, newSafeLogger(log.Default()))
	return &WhatsmeowTransport{
		client:        client,
		store:         store,
		qrPath:        qrPath,
		versionClient: &http.Client{Timeout: versionFetchTimeout},
	}, nil
}

// Start refreshes the WhatsApp Web version, connects, completes QR pairing if
// needed, and then dispatches text messages.
func (t *WhatsmeowTransport) Start(ctx context.Context, onMessage func(Incoming)) error {
	logger := log.Default()

	// Refresh package-global version state before registering handlers or
	// attempting any connection. This is single-threaded and happens once.
	if err := t.refreshWAVersion(ctx, logger); err != nil {
		logger.Printf("whatsapp: web version refresh failed; connection not attempted")
		return err
	}
	logger.Printf("whatsapp: web version refreshed")

	t.client.AddEventHandler(func(evt any) {
		msg, ok := evt.(*events.Message)
		if !ok || msg == nil || msg.Message == nil {
			return
		}
		info := msg.Info
		if info.IsFromMe {
			return
		}
		text := msg.Message.GetConversation()
		if text == "" && msg.Message.GetExtendedTextMessage() != nil {
			text = msg.Message.GetExtendedTextMessage().GetText()
		}
		if strings.TrimSpace(text) == "" {
			return
		}
		in := Incoming{
			From: authorizedSenderJID(&info).User,
			Chat: info.Chat.String(),
			Text: text,
			ID:   string(msg.Info.ID),
		}
		if info.Chat.Server == "g.us" {
			in.IsGroup = true
			in.GroupID = info.Chat.User
		}
		onMessage(in)
	})

	if t.client.Store.ID == nil {
		logger.Printf("whatsapp: pairing required; opening QR channel")
		qrChan, err := t.client.GetQRChannel(ctx)
		if err != nil {
			return err
		}
		if err := t.connectBounded(ctx, logger); err != nil {
			logger.Printf("whatsapp: connect failed (error_type=%T)", err)
			return err
		}
		logger.Printf("whatsapp: connect completed; waiting for QR event")

		firstQR := true
		for evt := range qrChan {
			switch evt.Event {
			case whatsmeow.QRChannelEventCode:
				if firstQR {
					logger.Printf("whatsapp: QR event received")
					firstQR = false
				}
				if err := t.writeQR(evt.Code); err != nil {
					logger.Printf("whatsapp: QR write failed")
					return err
				}
			case whatsmeow.QRChannelSuccess.Event:
				t.clearQR()
				logger.Printf("whatsapp: pairing complete")
			case whatsmeow.QRChannelTimeout.Event:
				logger.Printf("whatsapp: pairing terminal event=timeout")
				return errors.New("pairing QR expired; restart to pair again")
			case whatsmeow.QRChannelErrUnexpectedEvent.Event:
				logger.Printf("whatsapp: pairing terminal event=unexpected-state")
				return errors.New("unexpected pairing state; restart to pair again")
			case whatsmeow.QRChannelClientOutdated.Event:
				logger.Printf("whatsapp: pairing terminal event=client-outdated")
				return errors.New("whatsapp client is outdated after version refresh")
			case whatsmeow.QRChannelScannedWithoutMultidevice.Event:
				logger.Printf("whatsapp: pairing terminal event=scanned-without-multidevice")
				return errors.New("QR scanned but multidevice is not enabled on the primary phone")
			case whatsmeow.QRChannelEventPasskeyRequest:
				logger.Printf("whatsapp: pairing terminal event=passkey-request")
				return errors.New("passkey pairing requested but not supported")
			case whatsmeow.QRChannelEventPasskeyResponse:
				logger.Printf("whatsapp: pairing terminal event=passkey-response")
				return errors.New("passkey pairing is not supported")
			case whatsmeow.QRChannelEventError:
				// Never log evt.Error: it may contain pairing/session details.
				logger.Printf("whatsapp: pairing terminal event=error")
				return errors.New("pairing failed; restart to pair again")
			default:
				logger.Printf("whatsapp: unhandled pairing event")
				return errors.New("unexpected pairing event")
			}
		}
	} else {
		logger.Printf("whatsapp: already paired; skipping QR")
		if err := t.connectBounded(ctx, logger); err != nil {
			logger.Printf("whatsapp: connect failed (error_type=%T)", err)
			return err
		}
		logger.Printf("whatsapp: connect completed")
	}

	<-ctx.Done()
	return nil
}

// authorizedSenderJID returns the phone-number identity of the message sender.
// whatsmeow may address a message by LID instead of a phone number; in that
// case Sender holds the LID and SenderAlt holds the phone number ("sender_pn"
// for DMs or "participant_pn" for groups). The allowlist is keyed on phone
// numbers, so the alternative identity must be used when it is a PN JID.
// The returned JID is never logged; it is only used for the allowlist key.
func authorizedSenderJID(info *types.MessageInfo) types.JID {
	if info == nil {
		return types.JID{}
	}
	alt := info.SenderAlt
	lidAddressed := info.AddressingMode == types.AddressingModeLID ||
		info.Sender.Server == types.HiddenUserServer ||
		info.Sender.Server == types.HostedLIDServer
	if alt.User != "" && alt.Server == types.DefaultUserServer && lidAddressed {
		return alt
	}
	return info.Sender
}

// refreshWAVersion fetches the current WhatsApp Web client revision and
// applies it before any connection attempt. store.SetWAVersion mutates
// package-global state, so it must be called from exactly one goroutine before
// the client connects. On any failure no connection is attempted.
func (t *WhatsmeowTransport) refreshWAVersion(ctx context.Context, logger *log.Logger) error {
	client := t.versionClient
	if client == nil {
		client = &http.Client{Timeout: versionFetchTimeout}
	}
	fetchCtx, cancel := context.WithTimeout(ctx, versionFetchTimeout)
	defer cancel()

	latest, err := whatsmeow.GetLatestVersion(fetchCtx, client)
	if err != nil {
		if fetchCtx.Err() != nil {
			logger.Printf("whatsapp: web version refresh cancelled")
			return errVersionCanceled
		}
		logger.Printf("whatsapp: web version fetch failed")
		return errVersionFetchFailed
	}
	if !usableWAVersion(latest) {
		logger.Printf("whatsapp: web version response rejected")
		return errVersionInvalid
	}
	store.SetWAVersion(*latest)
	return nil
}

// usableWAVersion rejects unusable, downgraded or structurally unexpected
// version tuples before they are applied to package-global state.
func usableWAVersion(v *store.WAVersionContainer) bool {
	if v == nil || v.IsZero() {
		return false
	}
	if v[0] != 2 || v[1] != 3000 || v[2] == 0 {
		return false
	}
	return !v.LessThan(store.GetWAVersion())
}

// connectBounded bounds the connect attempt without imposing a deadline on the
// established WebSocket. The library reuses the ConnectContext context as the
// socket's parent (socket/framesocket.go:97 and client.go:566), so passing a
// context.WithTimeout directly would kill a successful connection after 45s.
func (t *WhatsmeowTransport) connectBounded(ctx context.Context, logger *log.Logger) error {
	connectCtx, cancel := context.WithCancel(ctx)
	connected := false
	defer func() {
		// On success this context is the WebSocket's parent context and must
		// stay alive until shutdown. Cancel only on failure/timeout.
		if !connected {
			cancel()
		}
	}()

	done := make(chan error, 1) // buffered: goroutine can always deliver
	go func() { done <- t.client.ConnectContext(connectCtx) }()

	timer := time.NewTimer(connectTimeout)
	defer timer.Stop()

	select {
	case err := <-done:
		if err != nil {
			return err
		}
		connected = true
		return nil
	case <-timer.C:
		logger.Printf("whatsapp: connect did not complete within %s", connectTimeout)
		cancel()
		return t.awaitConnectAbort(done, errors.New("whatsapp connect timed out"))
	case <-ctx.Done():
		cancel()
		return t.awaitConnectAbort(done, ctx.Err())
	}
}

// awaitConnectAbort reaps the ConnectContext goroutine after cancellation.
// The pinned library is expected to return promptly; the grace period is a
// defensive bound so a future regression cannot leave this caller blocked.
func (t *WhatsmeowTransport) awaitConnectAbort(done <-chan error, err error) error {
	grace := time.NewTimer(connectAbortGrace)
	defer grace.Stop()
	select {
	case <-done:
		return err
	case <-grace.C:
		// Do not leave an unmanaged socket if a future library version
		// ignores context cancellation.
		t.client.Disconnect()
		return err
	}
}

// Send replies only to an existing chat; it never initiates conversations.
func (t *WhatsmeowTransport) Send(ctx context.Context, to, text string) error {
	if text == "" {
		return nil
	}
	jid, err := types.ParseJID(to)
	if err != nil {
		return errors.New("invalid recipient")
	}
	sendCtx, cancel := context.WithTimeout(ctx, 20*time.Second)
	defer cancel()
	_, err = t.client.SendMessage(sendCtx, jid, &waE2E.Message{Conversation: proto.String(text)})
	return err
}

// Close disconnects and closes the session store.
func (t *WhatsmeowTransport) Close() error {
	t.client.Disconnect()
	return t.store.Close()
}

func (t *WhatsmeowTransport) writeQR(code string) error {
	t.mu.Lock()
	defer t.mu.Unlock()
	dir := filepath.Dir(t.qrPath)
	if err := os.MkdirAll(dir, 0700); err != nil {
		return err
	}
	tmp := t.qrPath + ".tmp"
	if err := os.WriteFile(tmp, []byte(code), 0600); err != nil {
		return err
	}
	return os.Rename(tmp, t.qrPath)
}

func (t *WhatsmeowTransport) clearQR() {
	t.mu.Lock()
	defer t.mu.Unlock()
	_ = os.Remove(t.qrPath)
}
