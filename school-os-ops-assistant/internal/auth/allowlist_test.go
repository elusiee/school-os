package auth

import "testing"

func TestAllowlistAcceptsOnlyExplicitNumbers(t *testing.T) {
	a := New([]string{"+1 (555) 010-2030", "2331234567@s.whatsapp.net"}, nil)
	if !a.IsAllowed("15550102030", false, "") {
		t.Fatal("authorized number rejected")
	}
	if !a.IsAllowed("2331234567", false, "") {
		t.Fatal("authorized JID rejected")
	}
	if a.IsAllowed("15550102031", false, "") {
		t.Fatal("unauthorized number accepted")
	}
	if a.IsAllowed("", false, "") {
		t.Fatal("empty sender accepted")
	}
}

func TestGroupsDeniedByDefault(t *testing.T) {
	a := New([]string{"15550102030"}, nil)
	if a.IsAllowed("15550102030", true, "group123") {
		t.Fatal("group message accepted without group allowlist")
	}
}

func TestExplicitGroupRequiresBothSenderAndGroup(t *testing.T) {
	a := New([]string{"15550102030"}, []string{"group123@s.whatsapp.net"})
	if !a.IsAllowed("15550102030", true, "group123") {
		t.Fatal("explicit group message rejected")
	}
	if a.IsAllowed("15550102031", true, "group123") {
		t.Fatal("unauthorized sender accepted in authorized group")
	}
	if a.IsAllowed("15550102030", true, "other") {
		t.Fatal("unauthorized group accepted")
	}
}
