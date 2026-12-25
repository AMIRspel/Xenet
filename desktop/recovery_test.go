package main

import (
	"app.xenet.desktop/internal/model"
	"testing"
)

func TestHealthDebounceAndCircuitBreaker(t *testing.T) {
	r := recovery{}
	for _, v := range []bool{false, false, true, false, false} {
		if r.sample(v) {
			t.Fatal("recovered prematurely")
		}
	}
	if !r.sample(false) {
		t.Fatal("missed outage")
	}
	r.restarts++
	for range 6 {
		if r.sample(false) {
			t.Fatal("restart loop")
		}
	}
	if r.sample(true) || r.misses != 0 || r.restarts != 0 {
		t.Fatal("healthy path did not reset budget")
	}
}

func TestRuntimeMTU(t *testing.T) {
	h := recovery{conservative: true}
	for _, tc := range []struct {
		mode, choice string
		want         int
	}{{"tun", "auto", 1280}, {"tun", "manual", 1400}, {"proxy", "auto", 1400}} {
		o := model.ConnectionOptions{Mode: tc.mode, MTUMode: tc.choice, MTU: 1400}
		if h.runtimeOptions(o).MTU != tc.want || o.MTU != 1400 {
			t.Fatal(tc)
		}
	}
}
