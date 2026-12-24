package core

import "testing"

func TestAdaptiveMTU(t *testing.T) {
	for _, c := range []struct {
		link int
		ssh  bool
		want int
	}{{1280, false, 1280}, {1500, true, 1380}, {1500, false, 1400}, {0, false, 1360}, {9000, true, 1400}, {1450, false, 1350}} {
		if got := adaptiveMTU(c.link, c.ssh); got != c.want {
			t.Fatal(c, got)
		}
	}
}
