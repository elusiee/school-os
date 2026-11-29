// Package logsvc reads bounded, redacted excerpts from the School OS backend
// log files in the school-mgt-backend-data volume. It never uses Docker logs,
// never accepts caller-supplied file paths and never executes commands.
package logsvc

import (
	"bytes"
	"compress/gzip"
	"encoding/json"
	"errors"
	"io"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strings"
	"time"

	"github.com/elusiee/school-os-ops-assistant/internal/redact"
)

const (
	jsonName = "school-os-api.jsonl"
	textName = "school-os-api.log"
)

var archiveRE = regexp.MustCompile(`^school-os-api-(\d{4}-\d{2}-\d{2})-\d+\.(jsonl|log)\.gz$`)
var levelRE = regexp.MustCompile(`\b(ERROR|WARN|WARNING|INFO|DEBUG|TRACE|FATAL)\b`)
var timestampRE = regexp.MustCompile(`^\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}:\d{2}(?:\.\d{3})?`)

// Query is a fully validated log query. All fields are bounded by the server.
type Query struct {
	Lines        int           `json:"lines"`
	MaxBytes     int           `json:"max_bytes"`
	Window       time.Duration `json:"window"`
	Severity     string        `json:"severity"`
	Keyword      string        `json:"keyword"`
	RequestID    string        `json:"request_id"`
	ContextLines int           `json:"context_lines"`
}

// Entry is one redacted log entry.
type Entry struct {
	Timestamp  string `json:"timestamp"`
	Level      string `json:"level"`
	Logger     string `json:"logger"`
	Message    string `json:"message"`
	StackTrace string `json:"stack_trace,omitempty"`
}

// Pattern is a repeated, normalized error message.
type Pattern struct {
	Count   int    `json:"count"`
	Level   string `json:"level"`
	Message string `json:"message"`
	First   string `json:"first"`
	Last    string `json:"last"`
}

// Result is a bounded, redacted log excerpt.
type Result struct {
	Source      string    `json:"source"`
	File        string    `json:"file,omitempty"`
	Query       Query     `json:"query"`
	Entries     []Entry   `json:"entries"`
	Patterns    []Pattern `json:"patterns"`
	Truncated   bool      `json:"truncated"`
	Unavailable string    `json:"unavailable,omitempty"`
}

// Service reads and filters log excerpts from a fixed directory.
type Service struct {
	logDir     string
	redactor   *redact.Redactor
	maxLines   int
	maxBytes   int
	maxWindow  time.Duration
	maxResults int
	now        func() time.Time
}

// New creates a log service. All limits are supplied by operator configuration.
func New(logDir string, r *redact.Redactor, maxLines, maxBytes int, maxWindow time.Duration, maxResults int) *Service {
	return &Service{
		logDir:     logDir,
		redactor:   r,
		maxLines:   maxLines,
		maxBytes:   maxBytes,
		maxWindow:  maxWindow,
		maxResults: maxResults,
		now:        time.Now,
	}
}

// Fetch returns a bounded, redacted excerpt for q.
func (s *Service) Fetch(q Query) Result {
	res := Result{Source: "school-mgt-backend-data:/app/storage/logs", Entries: []Entry{}, Patterns: []Pattern{}, Query: q}
	if q.Lines <= 0 || q.Lines > s.maxLines {
		q.Lines = s.maxLines
	}
	if q.MaxBytes <= 0 || q.MaxBytes > s.maxBytes {
		q.MaxBytes = s.maxBytes
	}
	if q.Window <= 0 || q.Window > s.maxWindow {
		q.Window = s.maxWindow
	}
	res.Query = q

	files := s.candidates(q.Window)
	if len(files) == 0 {
		res.Unavailable = "no backend log file found in the configured read-only logs directory"
		return res
	}
	cutoff := s.now().UTC().Add(-q.Window)
	for _, c := range files {
		entries, truncated, err := s.readFile(c.path, c.gzip, q, cutoff)
		if err != nil {
			continue
		}
		res.File = c.name
		res.Truncated = res.Truncated || truncated
		res.Entries = append(res.Entries, entries...)
		if len(res.Entries) >= q.Lines {
			break
		}
		if len(res.Entries) >= s.maxResults {
			break
		}
	}
	if len(res.Entries) > q.Lines {
		res.Entries = res.Entries[len(res.Entries)-q.Lines:]
		res.Truncated = true
	}
	res.Entries, res.Truncated = capEntries(res.Entries, q.MaxBytes, res.Truncated)
	res.Patterns = groupPatterns(res.Entries, s.maxResults)
	return res
}

type candidate struct {
	path string
	name string
	gzip bool
}

func (s *Service) candidates(window time.Duration) []candidate {
	primary := []candidate{}
	if exists(filepath.Join(s.logDir, jsonName)) {
		primary = append(primary, candidate{path: filepath.Join(s.logDir, jsonName), name: jsonName})
	} else if exists(filepath.Join(s.logDir, textName)) {
		primary = append(primary, candidate{path: filepath.Join(s.logDir, textName), name: textName})
	}
	if len(primary) == 0 {
		return nil
	}
	ext := filepath.Ext(primary[0].name)
	entries, err := os.ReadDir(filepath.Join(s.logDir, "archived"))
	if err != nil {
		return primary
	}
	var arcs []candidate
	for _, e := range entries {
		if e.IsDir() {
			continue
		}
		m := archiveRE.FindStringSubmatch(e.Name())
		if m == nil || m[2] != strings.TrimPrefix(ext, ".") {
			continue
		}
		date, err := time.Parse("2006-01-02", m[1])
		if err != nil || s.now().UTC().Sub(date) > window {
			continue
		}
		arcs = append(arcs, candidate{
			path: filepath.Join(s.logDir, "archived", e.Name()),
			name: "archived/" + e.Name(),
			gzip: true,
		})
	}
	sort.Slice(arcs, func(i, j int) bool { return arcs[i].name > arcs[j].name })
	if len(arcs) > 2 {
		arcs = arcs[:2]
	}
	return append(primary, arcs...)
}

func (s *Service) readFile(path string, gzipped bool, q Query, cutoff time.Time) ([]Entry, bool, error) {
	raw, truncated, err := readBoundedFile(path, gzipped, q.MaxBytes*4)
	if err != nil {
		return nil, false, err
	}
	lines := bytes.Split(raw, []byte("\n"))
	entries := make([]Entry, 0, len(lines))
	for i := 0; i < len(lines); i++ {
		line := strings.TrimSpace(string(lines[i]))
		if line == "" {
			continue
		}
		var e Entry
		if gzipped || strings.HasSuffix(path, jsonName) {
			var obj map[string]any
			if err := json.Unmarshal([]byte(line), &obj); err == nil {
				e = entryFromJSON(obj)
			} else {
				e = entryFromText(line)
			}
		} else {
			e = entryFromText(line)
		}
		if e.Message == "" {
			continue
		}
		if !withinWindow(e.Timestamp, cutoff) {
			continue
		}
		if q.Severity != "" && q.Severity != "ALL" && !strings.EqualFold(e.Level, q.Severity) {
			continue
		}
		if q.Keyword != "" && !strings.Contains(strings.ToLower(e.Message), strings.ToLower(q.Keyword)) {
			continue
		}
		if q.RequestID != "" && !strings.Contains(e.Message, q.RequestID) {
			continue
		}
		e.Message = s.redactor.Redact(e.Message)
		e.StackTrace = s.redactor.Redact(e.StackTrace)
		entries = append(entries, e)
		if len(entries) >= s.maxResults {
			truncated = true
			break
		}
	}
	if q.ContextLines > 0 && len(entries) > 0 {
		entries = addContext(entries, q.ContextLines, s.redactor)
	}
	return entries, truncated, nil
}

func entryFromJSON(obj map[string]any) Entry {
	str := func(k string) string {
		if v, ok := obj[k]; ok {
			if s, ok := v.(string); ok {
				return s
			}
		}
		return ""
	}
	e := Entry{
		Timestamp: str("timestamp"),
		Level:     strings.ToUpper(str("level")),
		Logger:    str("logger"),
		Message:   str("message"),
	}
	if e.StackTrace == "" {
		e.StackTrace = str("stack_trace")
	}
	if e.StackTrace == "" {
		e.StackTrace = str("exception")
	}
	return e
}

func entryFromText(line string) Entry {
	e := Entry{Message: line, Level: "INFO"}
	if m := levelRE.FindString(line); m != "" {
		switch strings.ToUpper(m) {
		case "WARNING":
			e.Level = "WARN"
		default:
			e.Level = strings.ToUpper(m)
		}
	}
	if m := timestampRE.FindString(line); m != "" {
		e.Timestamp = m
	}
	return e
}

func withinWindow(ts string, cutoff time.Time) bool {
	if ts == "" {
		return true
	}
	for _, layout := range []string{time.RFC3339Nano, time.RFC3339, "2006-01-02 15:04:05.000", "2006-01-02T15:04:05.000Z0700", "2006-01-02 15:04:05"} {
		if t, err := time.Parse(layout, ts); err == nil {
			return !t.Before(cutoff)
		}
	}
	return true
}

func addContext(entries []Entry, n int, r *redact.Redactor) []Entry {
	out := make([]Entry, 0, len(entries))
	seen := map[int]bool{}
	for i, e := range entries {
		if e.Level != "ERROR" && e.Level != "FATAL" {
			out = append(out, e)
			continue
		}
		start, end := i-n, i+n+1
		if start < 0 {
			start = 0
		}
		if end > len(entries) {
			end = len(entries)
		}
		for j := start; j < end; j++ {
			if seen[j] {
				continue
			}
			seen[j] = true
			cp := entries[j]
			cp.Message = r.Redact(cp.Message)
			cp.StackTrace = r.Redact(cp.StackTrace)
			out = append(out, cp)
		}
	}
	return out
}

func capEntries(entries []Entry, maxBytes int, truncated bool) ([]Entry, bool) {
	total := 0
	out := make([]Entry, 0, len(entries))
	for i := len(entries) - 1; i >= 0; i-- {
		b, _ := json.Marshal(entries[i])
		if total+len(b) > maxBytes {
			truncated = true
			break
		}
		total += len(b)
		out = append(out, entries[i])
	}
	for i, j := 0, len(out)-1; i < j; i, j = i+1, j-1 {
		out[i], out[j] = out[j], out[i]
	}
	return out, truncated
}

func groupPatterns(entries []Entry, limit int) []Pattern {
	type acc struct {
		count int
		p     Pattern
	}
	m := map[string]*acc{}
	for _, e := range entries {
		key := normalize(e.Message)
		if len(key) > 120 {
			key = key[:120]
		}
		a, ok := m[key]
		if !ok {
			a = &acc{p: Pattern{Level: e.Level, Message: e.Message, First: e.Timestamp, Last: e.Timestamp}}
			m[key] = a
		}
		a.count++
		a.p.Last = e.Timestamp
	}
	out := make([]Pattern, 0, len(m))
	for _, a := range m {
		a.p.Count = a.count
		out = append(out, a.p)
	}
	sort.Slice(out, func(i, j int) bool { return out[i].Count > out[j].Count })
	if len(out) > limit {
		out = out[:limit]
	}
	return out
}

var volatileRE = regexp.MustCompile(`(?i)([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9a-f]{16,}|\d{4,})`)

func normalize(s string) string {
	s = strings.ToLower(strings.TrimSpace(s))
	return volatileRE.ReplaceAllString(s, "*")
}

func readBoundedFile(path string, gzipped bool, max int) ([]byte, bool, error) {
	if gzipped {
		f, err := os.Open(path)
		if err != nil {
			return nil, false, err
		}
		defer f.Close()
		zr, err := gzip.NewReader(io.LimitReader(f, int64(max)*2))
		if err != nil {
			return nil, false, err
		}
		defer zr.Close()
		b, err := io.ReadAll(io.LimitReader(zr, int64(max)))
		return b, len(b) >= max, err
	}
	f, err := os.Open(path)
	if err != nil {
		return nil, false, err
	}
	defer f.Close()
	st, err := f.Stat()
	if err != nil {
		return nil, false, err
	}
	start := int64(0)
	truncated := false
	if st.Size() > int64(max) {
		start = st.Size() - int64(max)
		truncated = true
	}
	if _, err := f.Seek(start, io.SeekStart); err != nil {
		return nil, false, err
	}
	b, err := io.ReadAll(io.LimitReader(f, int64(max)))
	if start > 0 {
		if i := bytes.IndexByte(b, '\n'); i >= 0 {
			b = b[i+1:]
		}
	}
	return b, truncated, err
}

func exists(path string) bool {
	st, err := os.Stat(path)
	return err == nil && !st.IsDir()
}

// ErrInvalidQuery is returned for rejected query parameters.
var ErrInvalidQuery = errors.New("invalid log query")
