// Package tools defines the closed set of diagnostic tools and validates
// every argument independently of the LLM. Unknown tools and arguments are rejected.
package tools

import (
	"fmt"
	"regexp"
	"strconv"
	"strings"
)

type Arg struct {
	Name     string
	Kind     string // int, enum, string, bool
	Enum     []string
	Min      int
	Max      int
	MaxLen   int
	Default  string
	Required bool
}

type Spec struct {
	Name string
	Args []Arg
}

var baseSpecs = []Spec{
	{Name: "server_status"},
	{Name: "disk_status"},
	{Name: "memory_status"},
	{Name: "cpu_status"},
	{Name: "container_status", Args: []Arg{{Name: "name", Kind: "enum"}}},
	{Name: "container_metrics", Args: []Arg{{Name: "name", Kind: "enum"}}},
	{Name: "backend_health"},
	{Name: "nginx_status"},
	{Name: "tailscale_status"},
	{Name: "network_checks", Args: []Arg{{Name: "target", Kind: "enum", Required: true}}},
	{Name: "backend_logs", Args: []Arg{
		{Name: "lines", Kind: "int", Min: 1, Max: 500, Default: "100"},
		{Name: "window", Kind: "enum", Enum: []string{"15m", "30m", "1h", "6h", "24h"}, Default: "1h"},
		{Name: "severity", Kind: "enum", Enum: []string{"ERROR", "WARN", "INFO", "DEBUG", "ALL"}, Default: "ALL"},
		{Name: "keyword", Kind: "string", MaxLen: 120},
		{Name: "request_id", Kind: "string", MaxLen: 80},
		{Name: "context", Kind: "bool", Default: "false"},
	}},
	{Name: "backend_log_search", Args: []Arg{
		{Name: "keyword", Kind: "string", MaxLen: 120, Required: true},
		{Name: "lines", Kind: "int", Min: 1, Max: 100, Default: "50"},
		{Name: "window", Kind: "enum", Enum: []string{"15m", "30m", "1h", "6h", "24h"}, Default: "24h"},
		{Name: "severity", Kind: "enum", Enum: []string{"ERROR", "WARN", "INFO", "DEBUG", "ALL"}, Default: "ALL"},
	}},
}

var stringRE = regexp.MustCompile(`^[A-Za-z0-9 _.:/@?=&-]*$`)
var requestIDRE = regexp.MustCompile(`^[A-Za-z0-9._-]{1,80}$`)

// Validate checks tool name and all arguments against fixed schemas.
func Validate(tool string, raw map[string]any, containers, networkTargets []string) (map[string]string, error) {
	var spec *Spec
	for i := range baseSpecs {
		if baseSpecs[i].Name == tool {
			spec = &baseSpecs[i]
			break
		}
	}
	if spec == nil {
		return nil, fmt.Errorf("unknown tool %q", tool)
	}
	allowed := map[string]Arg{}
	for _, a := range spec.Args {
		a := a
		switch {
		case a.Name == "name":
			a.Enum = append([]string{}, containers...)
		case a.Name == "target":
			a.Enum = append([]string{}, networkTargets...)
		}
		allowed[a.Name] = a
	}
	for k := range raw {
		if _, ok := allowed[k]; !ok {
			return nil, fmt.Errorf("argument %q is not allowed for %s", k, tool)
		}
	}
	out := map[string]string{}
	for name, a := range allowed {
		v, present := raw[name]
		if !present || v == nil || v == "" {
			if a.Required {
				return nil, fmt.Errorf("argument %q is required for %s", name, tool)
			}
			if a.Default != "" {
				out[name] = a.Default
			}
			continue
		}
		s := fmt.Sprint(v)
		switch a.Kind {
		case "int":
			n, err := strconv.Atoi(s)
			if err != nil || n < a.Min || n > a.Max {
				return nil, fmt.Errorf("argument %q must be an integer between %d and %d", name, a.Min, a.Max)
			}
			out[name] = strconv.Itoa(n)
		case "enum":
			ok := false
			for _, e := range a.Enum {
				if e == s {
					ok = true
					break
				}
			}
			if !ok {
				return nil, fmt.Errorf("argument %q has an unsupported value", name)
			}
			out[name] = s
		case "bool":
			b, err := strconv.ParseBool(s)
			if err != nil {
				return nil, fmt.Errorf("argument %q must be a boolean", name)
			}
			out[name] = strconv.FormatBool(b)
		case "string":
			if len(s) > a.MaxLen {
				return nil, fmt.Errorf("argument %q is too long", name)
			}
			if name == "request_id" {
				if !requestIDRE.MatchString(s) {
					return nil, fmt.Errorf("argument %q has an invalid format", name)
				}
			} else if !stringRE.MatchString(s) {
				return nil, fmt.Errorf("argument %q contains unsupported characters", name)
			}
			out[name] = s
		default:
			return nil, fmt.Errorf("unsupported argument type for %q", name)
		}
	}
	return out, nil
}

// Names returns all allowlisted tool names.
func Names() []string {
	out := make([]string, 0, len(baseSpecs))
	for _, s := range baseSpecs {
		out = append(out, s.Name)
	}
	return out
}

// NormalizeBool is a small helper used by the HTTP diagnostics server.
func NormalizeBool(s string) bool {
	b, err := strconv.ParseBool(strings.TrimSpace(s))
	return err == nil && b
}
