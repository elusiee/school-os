// Package capture stores bounded, redacted diagnostic evidence locally.
// Only the application writes captures; the LLM cannot create or read files.
package capture

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/dispatcher"
)

// Payload is a bounded investigation snapshot.
type Payload struct {
	Question string                `json:"question"`
	Evidence []dispatcher.Evidence `json:"evidence"`
	Summary  string                `json:"summary,omitempty"`
	Patterns []map[string]any      `json:"identified_patterns,omitempty"`
}

// Manager creates and prunes local captures.
type Manager struct {
	dir       string
	maxCount  int
	maxBytes  int
	retention time.Duration
	now       func() time.Time
}

// New creates a capture manager with strict retention and size limits.
func New(dir string, retentionDays, maxCount, maxBytes int) (*Manager, error) {
	if dir == "" || retentionDays <= 0 || maxCount <= 0 || maxBytes <= 0 {
		return nil, errors.New("invalid capture settings")
	}
	if err := os.MkdirAll(dir, 0700); err != nil {
		return nil, err
	}
	return &Manager{dir: dir, retention: time.Duration(retentionDays) * 24 * time.Hour, maxCount: maxCount, maxBytes: maxBytes, now: time.Now}, nil
}

// Cleanup removes expired captures and enforces the count limit. It is called
// on startup and after writes, never by a background poller.
func (m *Manager) Cleanup() error {
	entries, err := os.ReadDir(m.dir)
	if err != nil {
		return err
	}
	var files []os.FileInfo
	for _, e := range entries {
		if e.IsDir() || !strings.HasPrefix(e.Name(), "capture-") || !strings.HasSuffix(e.Name(), ".json") {
			continue
		}
		info, err := e.Info()
		if err == nil {
			files = append(files, info)
		}
	}
	sort.Slice(files, func(i, j int) bool { return files[i].ModTime().After(files[j].ModTime()) })
	cutoff := m.now().Add(-m.retention)
	for i, f := range files {
		if f.ModTime().Before(cutoff) || i >= m.maxCount {
			_ = os.Remove(filepath.Join(m.dir, f.Name()))
		}
	}
	return nil
}

// Save writes one redacted, bounded capture and returns its identifier.
func (m *Manager) Save(payload Payload) (string, error) {
	doc := struct {
		ID        string `json:"id"`
		CreatedAt string `json:"created_at"`
		Payload
	}{
		CreatedAt: m.now().UTC().Format(time.RFC3339),
		Payload:   payload,
	}
	var random [8]byte
	if _, err := rand.Read(random[:]); err != nil {
		return "", err
	}
	id := m.now().UTC().Format("20060102T150405") + "-" + hex.EncodeToString(random[:])
	doc.ID = id
	b, err := json.MarshalIndent(doc, "", "  ")
	if err != nil {
		return "", err
	}
	if len(b) > m.maxBytes {
		return "", errors.New("capture exceeds configured size limit")
	}
	name := "capture-" + id + ".json"
	if strings.ContainsAny(name, `/\`) {
		return "", errors.New("invalid capture name")
	}
	path := filepath.Join(m.dir, name)
	f, err := os.OpenFile(path, os.O_WRONLY|os.O_CREATE|os.O_EXCL, 0600)
	if err != nil {
		return "", err
	}
	_, writeErr := f.Write(b)
	closeErr := f.Close()
	if writeErr != nil || closeErr != nil {
		_ = os.Remove(path)
		return "", errors.New("could not write capture")
	}
	_ = m.Cleanup()
	return id, nil
}
