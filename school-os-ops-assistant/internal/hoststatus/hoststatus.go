// Package hoststatus reads a small, fixed set of host diagnostic files.
// It never executes commands and never accepts caller-supplied paths.
package hoststatus

import (
	"bufio"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Reader reads host CPU, memory, uptime, load and interface counters.
// procDir and sysDir are fixed read-only bind mounts from the host.
type Reader struct {
	procDir string
	sysDir  string
	mu      sync.Mutex
	lastCPU *cpuValues
	now     func() time.Time
}

// New creates a Reader for the given fixed directories.
func New(procDir, sysDir string) *Reader {
	return &Reader{procDir: procDir, sysDir: sysDir, now: time.Now}
}

type cpuValues struct {
	total uint64
	idle  uint64
}

// CPU returns a CPU usage sample. The first sample has no delta and is marked as such.
func (r *Reader) CPU() (map[string]any, error) {
	vals, err := r.readCPU()
	if err != nil {
		return nil, err
	}
	r.mu.Lock()
	defer r.mu.Unlock()
	out := map[string]any{
		"sample_time": r.now().UTC().Format(time.RFC3339),
		"note":        "percentage is computed between two consecutive samples",
	}
	if r.lastCPU != nil {
		dt := vals.total - r.lastCPU.total
		di := vals.idle - r.lastCPU.idle
		if dt > 0 {
			out["usage_percent"] = round2(float64(dt-di) / float64(dt) * 100)
		}
	} else {
		out["usage_percent"] = nil
	}
	out["logical_cpus"] = countCPUs(r.procDir)
	r.lastCPU = vals
	return out, nil
}

// Memory returns host memory and swap information from /proc/meminfo.
func (r *Reader) Memory() (map[string]any, error) {
	f, err := r.openFixed("meminfo")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	kv := map[string]uint64{}
	sc := bufio.NewScanner(io.LimitReader(f, 256*1024))
	for sc.Scan() {
		parts := strings.Fields(sc.Text())
		if len(parts) >= 2 {
			v, err := strconv.ParseUint(parts[1], 10, 64)
			if err == nil {
				kv[strings.TrimSuffix(parts[0], ":")] = v
			}
		}
	}
	if err := sc.Err(); err != nil {
		return nil, err
	}
	out := map[string]any{
		"total_kb":      kv["MemTotal"],
		"free_kb":       kv["MemFree"],
		"available_kb":  kv["MemAvailable"],
		"swap_total_kb": kv["SwapTotal"],
		"swap_free_kb":  kv["SwapFree"],
	}
	if kv["SwapTotal"] > 0 {
		out["swap_configured"] = true
		out["swap_used_kb"] = kv["SwapTotal"] - kv["SwapFree"]
	} else {
		out["swap_configured"] = false
	}
	return out, nil
}

// Uptime returns host uptime in seconds from /proc/uptime.
func (r *Reader) Uptime() (map[string]any, error) {
	f, err := r.openFixed("uptime")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	raw, err := io.ReadAll(io.LimitReader(f, 4096))
	if err != nil {
		return nil, err
	}
	parts := strings.Fields(string(raw))
	if len(parts) == 0 {
		return nil, errors.New("empty uptime source")
	}
	secs, err := strconv.ParseFloat(parts[0], 64)
	if err != nil {
		return nil, err
	}
	return map[string]any{"uptime_seconds": secs, "uptime_hours": round2(secs / 3600)}, nil
}

// Load returns the 1/5/15 minute load averages from /proc/loadavg.
func (r *Reader) Load() (map[string]any, error) {
	f, err := r.openFixed("loadavg")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	raw, err := io.ReadAll(io.LimitReader(f, 4096))
	if err != nil {
		return nil, err
	}
	parts := strings.Fields(string(raw))
	if len(parts) < 3 {
		return nil, errors.New("unexpected loadavg format")
	}
	one, _ := strconv.ParseFloat(parts[0], 64)
	five, _ := strconv.ParseFloat(parts[1], 64)
	fifteen, _ := strconv.ParseFloat(parts[2], 64)
	return map[string]any{"load1": one, "load5": five, "load15": fifteen}, nil
}

// Net returns cumulative interface counters from /proc/net/dev.
func (r *Reader) Net() (map[string]any, error) {
	f, err := r.openFixed("net/dev")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	ifaces := map[string]any{}
	sc := bufio.NewScanner(io.LimitReader(f, 256*1024))
	for sc.Scan() {
		line := sc.Text()
		idx := strings.IndexByte(line, ':')
		if idx < 0 {
			continue
		}
		name := strings.TrimSpace(line[:idx])
		fields := strings.Fields(line[idx+1:])
		if len(fields) < 16 || name == "" || strings.ContainsAny(name, "/..") {
			continue
		}
		rx, _ := strconv.ParseUint(fields[0], 10, 64)
		tx, _ := strconv.ParseUint(fields[8], 10, 64)
		ifaces[name] = map[string]any{"rx_bytes": rx, "tx_bytes": tx}
	}
	if err := sc.Err(); err != nil {
		return nil, err
	}
	return map[string]any{"interfaces": ifaces}, nil
}

// Tailscale reports only interface-level state from fixed sysfs files.
// Peer lists are intentionally not available.
func (r *Reader) Tailscale(iface string) (map[string]any, error) {
	if iface == "" || strings.ContainsAny(iface, "/. \t\r\n") {
		return nil, errors.New("invalid interface name")
	}
	base := filepath.Join(r.sysDir, "class", "net", iface)
	out := map[string]any{"interface": iface, "peer_list_available": false}
	if flags, err := readBounded(filepath.Join(base, "flags"), 4096); err == nil {
		v, err := strconv.ParseUint(strings.TrimSpace(flags), 0, 64)
		if err == nil {
			out["up"] = v&0x1 != 0
			out["flags"] = v
		}
	} else {
		out["up"] = nil
	}
	if state, err := readBounded(filepath.Join(base, "operstate"), 4096); err == nil {
		out["operstate"] = strings.TrimSpace(state)
	}
	return out, nil
}

func (r *Reader) openFixed(name string) (*os.File, error) {
	if name == "" || strings.Contains(name, "..") || strings.HasPrefix(name, "/") {
		return nil, errors.New("invalid fixed diagnostic file")
	}
	return os.Open(filepath.Join(r.procDir, filepath.FromSlash(name)))
}

func (r *Reader) readCPU() (*cpuValues, error) {
	f, err := r.openFixed("stat")
	if err != nil {
		return nil, err
	}
	defer f.Close()
	line, err := bufio.NewReader(io.LimitReader(f, 8192)).ReadString('\n')
	if err != nil && err != io.EOF {
		return nil, err
	}
	fields := strings.Fields(line)
	if len(fields) < 9 || fields[0] != "cpu" {
		return nil, errors.New("unexpected /proc/stat format")
	}
	var vals cpuValues
	for i, f := range fields[1:] {
		v, err := strconv.ParseUint(f, 10, 64)
		if err != nil {
			return nil, err
		}
		vals.total += v
		if i == 3 || i == 4 {
			vals.idle += v
		}
	}
	return &vals, nil
}

func countCPUs(procDir string) int {
	f, err := os.Open(filepath.Join(procDir, "stat"))
	if err != nil {
		return 0
	}
	defer f.Close()
	sc := bufio.NewScanner(io.LimitReader(f, 512*1024))
	n := 0
	for sc.Scan() {
		if strings.HasPrefix(sc.Text(), "cpu") && len(strings.Fields(sc.Text())) > 0 && strings.Fields(sc.Text())[0] != "cpu" {
			n++
		}
	}
	return n
}

func readBounded(path string, max int) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	b, err := io.ReadAll(io.LimitReader(f, int64(max)))
	return string(b), err
}

func round2(v float64) float64 {
	return float64(int(v*100+0.5)) / 100
}

// Unavailable builds a consistent "source unavailable" result.
func Unavailable(source, reason string) map[string]any {
	return map[string]any{"available": false, "source": source, "reason": reason, "at": time.Now().UTC().Format(time.RFC3339)}
}

// Errorf formats a bounded diagnostic error without exposing file contents.
func Errorf(format string, args ...any) error { return fmt.Errorf(format, args...) }
