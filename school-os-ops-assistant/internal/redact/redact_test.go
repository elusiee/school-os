package redact

import (
	"strings"
	"testing"
)

func TestRedactsCommonSecrets(t *testing.T) {
	r, err := New(nil, true, true)
	if err != nil {
		t.Fatal(err)
	}
	input := strings.Join([]string{
		"Authorization: Bearer abcdefghijklmnopqrstuvwxyz123456",
		"token=supersecretvalue123",
		"password: hunter2secret",
		"api_key=AKIA1234567890ABCDEF",
		"Cookie: session=abcdef1234567890",
		"jdbc:postgres://admin:pa55word@db.internal:5432/school",
		"user=owner@example.com phone=+15550102030",
		"jwt=eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U",
	}, "\n")
	out := r.Redact(input)
	for _, secret := range []string{
		"abcdefghijklmnopqrstuvwxyz123456", "supersecretvalue123", "hunter2secret",
		"AKIA1234567890ABCDEF", "session=abcdef1234567890", "pa55word",
		"owner@example.com", "+15550102030", "eyJhbGciOiJIUzI1NiJ9",
	} {
		if strings.Contains(out, secret) {
			t.Errorf("secret not redacted: %s", secret)
		}
	}
	if !strings.Contains(out, "[REDACTED") {
		t.Fatal("expected redaction markers")
	}
}

func TestRedactsQuotedJSONFields(t *testing.T) {
	r, err := New(nil, true, true)
	if err != nil {
		t.Fatal(err)
	}
	input := `{"password":"hunter2secret","api_key":"AKIA1234567890ABCDEF","Authorization":"Bearer abcdefghijklmnop1234","Cookie":"session=abcdef123456"}`
	out := r.Redact(input)
	for _, secret := range []string{"hunter2secret", "AKIA1234567890ABCDEF", "abcdefghijklmnop1234", "session=abcdef123456"} {
		if strings.Contains(out, secret) {
			t.Errorf("quoted secret not redacted: %s -> %s", secret, out)
		}
	}
}

func TestExtraPatternMustCompile(t *testing.T) {
	if _, err := New([]string{"("}, true, true); err == nil {
		t.Fatal("invalid regex must fail closed")
	}
	r, err := New([]string{"CUSTOMSECRET-[0-9]+"}, true, true)
	if err != nil {
		t.Fatal(err)
	}
	if got := r.Redact("value CUSTOMSECRET-12345 here"); strings.Contains(got, "CUSTOMSECRET-12345") {
		t.Fatal("custom pattern not applied")
	}
}

func TestRedactBytesBoundsInput(t *testing.T) {
	r, _ := New(nil, true, true)
	got := r.RedactBytes([]byte("0123456789abcdef"), 4)
	if len(got) > 16 || !strings.HasPrefix(got, "0123") {
		t.Fatalf("unexpected bounded output %q", got)
	}
}
