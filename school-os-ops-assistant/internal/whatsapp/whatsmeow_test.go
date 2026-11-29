//go:build whatsapp_whatsmeow

package whatsapp

import (
	"bytes"
	"context"
	"errors"
	"io"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/auth"
	"go.mau.fi/whatsmeow/store"
	"go.mau.fi/whatsmeow/types"
)

type roundTripFunc func(*http.Request) (*http.Response, error)

func (f roundTripFunc) RoundTrip(r *http.Request) (*http.Response, error) { return f(r) }

func htmlResponse(status int, body string) *http.Response {
	return &http.Response{
		StatusCode: status,
		Body:       io.NopCloser(strings.NewReader(body)),
		Header:     make(http.Header),
	}
}

func preserveWAVersion(t *testing.T) {
	t.Helper()
	original := store.GetWAVersion()
	t.Cleanup(func() { store.SetWAVersion(original) })
}

func TestRefreshWAVersionSucceedsAndApplies(t *testing.T) {
	preserveWAVersion(t)
	client := &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
		return htmlResponse(http.StatusOK, `"client_revision":1052769028,`), nil
	})}
	tr := &WhatsmeowTransport{versionClient: client}
	var logs bytes.Buffer
	logger := log.New(&logs, "", 0)

	if err := tr.refreshWAVersion(context.Background(), logger); err != nil {
		t.Fatalf("refresh failed: %v", err)
	}
	want := store.WAVersionContainer{2, 3000, 1052769028}
	if got := store.GetWAVersion(); got != want {
		t.Fatalf("version not applied: got %v want %v", got, want)
	}
	if strings.Contains(logs.String(), "1052769028") {
		t.Fatalf("version number should not be logged: %s", logs.String())
	}
}

func TestRefreshWAVersionCancellation(t *testing.T) {
	preserveWAVersion(t)
	client := &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
		<-r.Context().Done()
		return nil, r.Context().Err()
	})}
	tr := &WhatsmeowTransport{versionClient: client}
	logger := log.New(io.Discard, "", 0)

	ctx, cancel := context.WithTimeout(context.Background(), 60*time.Millisecond)
	defer cancel()
	if err := tr.refreshWAVersion(ctx, logger); !errors.Is(err, errVersionCanceled) {
		t.Fatalf("expected cancellation error, got %v", err)
	}

	canceled, stop := context.WithCancel(context.Background())
	stop()
	if err := tr.refreshWAVersion(canceled, logger); !errors.Is(err, errVersionCanceled) {
		t.Fatalf("expected pre-cancelled error, got %v", err)
	}
}

func TestRefreshWAVersionRejectsInvalidResponses(t *testing.T) {
	preserveWAVersion(t)
	logger := log.New(io.Discard, "", 0)

	cases := []struct {
		name string
		body string
		want error
	}{
		{"missing revision", `"unrelated":123`, errVersionFetchFailed},
		{"zero revision", `"client_revision":0,`, errVersionInvalid},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			client := &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
				return htmlResponse(http.StatusOK, tc.body), nil
			})}
			tr := &WhatsmeowTransport{versionClient: client}
			if err := tr.refreshWAVersion(context.Background(), logger); !errors.Is(err, tc.want) {
				t.Fatalf("expected %v, got %v", tc.want, err)
			}
		})
	}

	// Non-200 responses can contain the raw body in the upstream error.
	var logs bytes.Buffer
	client := &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
		return htmlResponse(http.StatusServiceUnavailable, "SECRET_RESPONSE_MARKER"), nil
	})}
	tr := &WhatsmeowTransport{versionClient: client}
	err := tr.refreshWAVersion(context.Background(), log.New(&logs, "", 0))
	if !errors.Is(err, errVersionFetchFailed) {
		t.Fatalf("expected fetch failure, got %v", err)
	}
	if strings.Contains(err.Error(), "SECRET_RESPONSE_MARKER") || strings.Contains(logs.String(), "SECRET_RESPONSE_MARKER") {
		t.Fatalf("server response leaked: err=%q logs=%q", err.Error(), logs.String())
	}
}

func TestStartDoesNotConnectWhenVersionRefreshFails(t *testing.T) {
	preserveWAVersion(t)
	client := &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
		return nil, errors.New("network unavailable")
	})}
	// A nil client would panic if Start proceeded to connection setup.
	tr := &WhatsmeowTransport{versionClient: client}
	err := tr.Start(context.Background(), func(Incoming) {})
	if !errors.Is(err, errVersionFetchFailed) {
		t.Fatalf("expected fetch failure before connection, got %v", err)
	}
}

func TestVersionRefreshPreservesSessionStorage(t *testing.T) {
	preserveWAVersion(t)
	dir := t.TempDir()
	transport, err := NewWhatsmeowTransport(dir, filepath.Join(dir, "pairing-qr.txt"))
	if err != nil {
		t.Fatalf("transport setup failed: %v", err)
	}
	tr := transport.(*WhatsmeowTransport)
	defer func() { _ = tr.Close() }()

	before, err := tr.store.GetAllDevices(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	tr.versionClient = &http.Client{Transport: roundTripFunc(func(r *http.Request) (*http.Response, error) {
		return htmlResponse(http.StatusOK, `"client_revision":1052769028,`), nil
	})}
	if err := tr.refreshWAVersion(context.Background(), log.New(io.Discard, "", 0)); err != nil {
		t.Fatalf("refresh failed: %v", err)
	}
	after, err := tr.store.GetAllDevices(context.Background())
	if err != nil {
		t.Fatal(err)
	}
	if len(before) != len(after) {
		t.Fatalf("session records changed: %d -> %d", len(before), len(after))
	}
	if _, err := os.Stat(filepath.Join(dir, "whatsapp.db")); err != nil {
		t.Fatalf("session database missing after refresh: %v", err)
	}
}

func TestAuthorizedSenderJIDPrefersPhoneAlternative(t *testing.T) {
	pn := "2348139746712"
	lid := "7744112233"

	cases := []struct {
		name string
		info types.MessageInfo
		want string
	}{
		{
			name: "lid addressing mode uses sender_pn",
			info: types.MessageInfo{MessageSource: types.MessageSource{
				Sender:         types.NewJID(lid, types.HiddenUserServer),
				SenderAlt:      types.NewJID(pn, types.DefaultUserServer),
				AddressingMode: types.AddressingModeLID,
			}},
			want: pn,
		},
		{
			name: "lid server without mode uses sender_pn",
			info: types.MessageInfo{MessageSource: types.MessageSource{
				Sender:    types.NewJID(lid, types.HiddenUserServer),
				SenderAlt: types.NewJID(pn, types.DefaultUserServer),
			}},
			want: pn,
		},
		{
			name: "pn addressing keeps pn sender and ignores lid alternative",
			info: types.MessageInfo{MessageSource: types.MessageSource{
				Sender:         types.NewJID(pn, types.DefaultUserServer),
				SenderAlt:      types.NewJID(lid, types.HiddenUserServer),
				AddressingMode: types.AddressingModePN,
			}},
			want: pn,
		},
		{
			name: "missing phone alternative keeps original sender",
			info: types.MessageInfo{MessageSource: types.MessageSource{
				Sender:         types.NewJID(lid, types.HiddenUserServer),
				AddressingMode: types.AddressingModeLID,
			}},
			want: lid,
		},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			got := authorizedSenderJID(&tc.info).User
			if got != tc.want {
				t.Fatalf("sender mismatch: got %q want %q", got, tc.want)
			}
		})
	}
}

func TestLIDAddressedMessagePassesPhoneNumberAllowlist(t *testing.T) {
	info := types.MessageInfo{MessageSource: types.MessageSource{
		Sender:         types.NewJID("7744112233", types.HiddenUserServer),
		SenderAlt:      types.NewJID("2348139746712", types.DefaultUserServer),
		AddressingMode: types.AddressingModeLID,
	}}
	allow := auth.New([]string{"2348139746712"}, nil)
	from := authorizedSenderJID(&info).User
	if !allow.IsAllowed(from, false, "") {
		t.Fatalf("allowlist rejected derived phone number %q", from)
	}
}
