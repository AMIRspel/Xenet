package nettest

import (
	"crypto/sha256"
	"fmt"
	"strings"
	"testing"
)

func TestDownloadIntegrity(t *testing.T) {
	a := ReleaseAsset{Name: "Xenet-1.2.3-linux-amd64.deb", Size: 3, Digest: fmt.Sprintf("sha256:%x", sha256.Sum256([]byte("abc")))}
	if chooseAsset("v1.2.3", "linux-amd64.deb", []ReleaseAsset{a}) != a {
		t.Fatal("missing deb")
	}
	for _, tag := range []string{"v1.2.4", "../1.2.3", "v1.2.3-beta"} {
		if chooseAsset(tag, "linux-amd64.deb", []ReleaseAsset{a}).Name != "" {
			t.Fatal(tag)
		}
	}
	for _, s := range []string{"abc", "ab", "abd", "abcd"} {
		_, e := readVerified(strings.NewReader(s), a, func(int) {})
		if (e == nil) != (s == "abc") {
			t.Fatal(s, e)
		}
	}
}
