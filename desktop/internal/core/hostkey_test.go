package core

import "testing"

func TestServerKeyContinuity(t *testing.T) {
	dir := t.TempDir()
	for _, tc := range []struct {
		endpoint, key string
		want          error
	}{
		{"a:22", "first", nil}, {"a:22", "first", nil}, {"a:22", "changed", errHostKeyChanged}, {"a:22", "first", nil}, {"a:23", "changed", nil},
	} {
		if err := checkServerKey(dir, tc.endpoint, tc.key); err != tc.want {
			t.Fatal(tc, err)
		}
	}
}
