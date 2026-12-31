package nettest

import (
	"context"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strconv"
	"sync/atomic"
	"testing"
)

// No endpoint may fall back to the physical network if the exit refuses CONNECT.
func TestCountryKeepsFallbackOnTunnel(t *testing.T) {
	var count atomic.Int32
	proxy := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, req *http.Request) {
		count.Add(1)
		if req.Method != http.MethodConnect {
			t.Errorf("unexpected method %s", req.Method)
		}
		w.WriteHeader(http.StatusBadGateway)
	}))
	defer proxy.Close()
	endpoint, err := url.Parse(proxy.URL)
	if err != nil {
		t.Fatal(err)
	}
	port, err := strconv.Atoi(endpoint.Port())
	if err != nil {
		t.Fatal(err)
	}
	if name := Country(context.Background(), port); name != "" {
		t.Error("Expected no exit country")
	}
	if count.Load() != 3 {
		t.Fatalf("Expected all attempts via the tunnel, got %d", count.Load())
	}
}
