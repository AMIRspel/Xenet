package main

import "testing"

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
