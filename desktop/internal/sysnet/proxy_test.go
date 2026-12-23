package sysnet

import (
	"errors"
	"testing"
)

func TestProxyRestore(t *testing.T) {
	for _, fail := range []bool{false, true} {
		values := []string{"original", "off"}
		field := func(i int, v string) setting {
			return setting{v, func() (string, error) { return values[i], nil }, func(next string) error {
				if fail && i == 1 {
					return errors.New("permission denied")
				}
				values[i] = next
				return nil
			}}
		}
		restore, err := applyProxy([]setting{field(0, "local"), field(1, "on")})
		if fail {
			if err == nil || values[0] != "original" || values[1] != "off" {
				t.Fatal("failed rollback", values, err)
			}
			continue
		}
		if err != nil || values[0] != "local" || values[1] != "on" {
			t.Fatal("setup", values, err)
		}
		values[0] = "manual edit"
		if err := restore(); err != nil || values[0] != "manual edit" || values[1] != "off" {
			t.Fatal("restore", values, err)
		}
	}
}
