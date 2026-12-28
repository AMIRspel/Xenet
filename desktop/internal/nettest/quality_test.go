package nettest

import (
	"app.xenet.desktop/internal/model"
	"context"
	"fmt"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"testing"
	"time"
)

func TestRankByCurrentSpeedAndPing(t *testing.T) {
	profiles := []model.Profile{{ID: "fast"}, {ID: "steady"}, {ID: "dead"}}
	var r model.TestResult
	summarize(&r, []int64{10, 20, -1, 30, 40})
	if r.Loss != 20 || r.Jitter != 10 {
		t.Fatal(r)
	}
	r.Ping = 80
	r.Mbps = 25
	steady := model.TestResult{Ping: 110, Mbps: 10, Jitter: 5, Samples: 5}
	results := map[string]model.TestResult{"fast": r, "steady": steady, "dead": {Error: "TIMEOUT", Ping: -1}}
	if PickBest(profiles, results).ID != "fast" {
		t.Fatal("ranking used stale DNS metrics")
	}
	if PickBest(profiles, resultsWithoutGood()) != nil {
		t.Fatal("failed server selected")
	}
}
func resultsWithoutGood() map[string]model.TestResult {
	return map[string]model.TestResult{"dead": {Error: "TIMEOUT", Ping: -1}}
}

func TestProbeXrayLoopback(t *testing.T) {
	if os.Getenv("XENET_TEST_CORE") == "" {
		t.Skip("requires Xray")
	}
	udp, e := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if e != nil {
		t.Fatal(e)
	}
	defer udp.Close()
	l, e := net.Listen("tcp4", "127.0.0.1:0")
	if e != nil {
		t.Fatal(e)
	}
	port := l.Addr().(*net.TCPAddr).Port
	l.Close()
	cfg := fmt.Sprintf(`{"inbounds":[{"listen":"127.0.0.1","port":%d,"protocol":"socks","settings":{"udp":true}}],"outbounds":[{"protocol":"freedom","settings":{"finalRules":[{"action":"allow","ip":["127.0.0.1"]}],"redirect":"%s"}}]}`, port, udp.LocalAddr())
	path := t.TempDir() + "/test.json"
	if e = os.WriteFile(path, []byte(cfg), 0600); e != nil {
		t.Fatal(e)
	}
	cmd := exec.Command("xray", "run", "-c", path)
	if e = cmd.Start(); e != nil {
		t.Fatal(e)
	}
	defer func() { cmd.Process.Kill(); cmd.Wait() }()
	for i := 0; i < 60; i++ {
		c, err := net.Dial("tcp", l.Addr().String())
		if err == nil {
			c.Close()
			break
		}
		time.Sleep(30 * time.Millisecond)
	}
	go func() {
		for i := 0; i < 5; i++ {
			var q [512]byte
			n, addr, err := udp.ReadFromUDP(q[:])
			if err != nil || n < 12 {
				return
			}
			if i == 2 {
				continue
			}
			q[2] |= 128
			udp.WriteToUDP(q[:n], addr)
		}
	}()
	var r model.TestResult
	probeQuality(context.Background(), &r, port, "127.0.0.1")
	if r.Samples != 5 || r.Loss != 20 || r.Jitter < 0 {
		t.Fatal(r)
	}
}

func TestDownloadFallbackAndRanking(t *testing.T) {
	proxy := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path == "/blocked" {
			http.Error(w, "denied", http.StatusForbidden)
			return
		}
		if r.URL.Path == "/portal" {
			w.Header().Set("Content-Type", "text/html")
			w.Write([]byte("login"))
			return
		}
		w.Header().Set("Content-Type", "application/octet-stream")
		w.Header().Set("Content-Range", "bytes 0-65535/10485760")
		w.WriteHeader(http.StatusPartialContent)
		// Span a Windows clock tick so the loopback sample has a measurable duration.
		w.(http.Flusher).Flush()
		time.Sleep(25 * time.Millisecond)
		w.Write(make([]byte, 65536))
	}))
	defer proxy.Close()
	port := proxy.Listener.Addr().(*net.TCPAddr).Port
	run := func(id string, ping int64, path string) model.TestResult {
		return downloadResult(context.Background(), id, port, ping, "http://sample.invalid/blocked", "http://sample.invalid/"+path, 65536, time.Second)
	}
	measured := run("speed", 130, "download")
	if noPing := run("noPing", -1, "download"); noPing.Error != "" || noPing.Ping < 1 || noPing.Mbps <= 0 {
		t.Fatal(noPing)
	}
	partial := run("ping", 42, "blocked")
	dead := run("dead", -1, "blocked")
	if measured.Error != "" || measured.Ping != 130 || measured.Mbps <= 0 || measured.Bytes != 65536 {
		t.Fatal(measured)
	}
	if partial.Error != "" || partial.Ping != 42 || partial.Mbps != -1 || partial.Bytes != 0 {
		t.Fatal(partial)
	}
	if dead.Error != "HTTP_403" || dead.Ping >= 0 {
		t.Fatal(dead)
	}
	profiles := []model.Profile{{ID: "ping"}, {ID: "dead"}, {ID: "speed"}}
	results := map[string]model.TestResult{"ping": partial, "dead": dead, "speed": measured}
	if best := PickBest(profiles, results); best == nil || best.ID != "speed" {
		t.Fatal(best)
	}
	delete(results, "speed")
	if best := PickBest(profiles, results); best == nil || best.ID != "ping" {
		t.Fatal(best)
	}
	client := proxyClient(port, time.Second)
	defer client.CloseIdleConnections()
	if _, err := probeOnce(context.Background(), client, "http://sample.invalid/portal"); err == nil {
		t.Fatal("portal counted as ping")
	}
}
