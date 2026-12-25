package nettest

import (
	"app.xenet.desktop/internal/model"
	"context"
	"fmt"
	"net"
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
