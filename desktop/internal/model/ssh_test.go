package model

import (
	"strings"
	"testing"
)

func TestSSHKeyOnlyEdit(t *testing.T) {
	in := SSHInput{ID: "existing", User: "updated", Port: 22, Host: "example.org"}
	out, err := SSHOutbounds(in, `[{"protocol":"ssh","settings":{"privateKey":"sample","passphrase":"phrase","sni":"old"}}]`)
	if err != nil || !strings.Contains(out, "sample") || !strings.Contains(out, "phrase") || strings.Contains(out, "old") || !strings.Contains(out, "updated") {
		t.Fatal("SSH settings were lost")
	}
	if _, err := SSHOutbounds(in, "{"); err == nil {
		t.Fatal("accepted corrupt original")
	}
}
