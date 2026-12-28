package nettest

import (
	"app.xenet.desktop/internal/core"
	"context"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"sync/atomic"
	"testing"
	"time"

	"app.xenet.desktop/internal/model"
)

func sample(id string, idle, loaded int64, rate float64) SmartSample {
	return SmartSample{Profile: model.Profile{ID: id, Host: id}, Result: model.TestResult{ID: id, Kind: "real", Ping: idle, Mbps: rate}, Loaded: loaded}
}

func TestSmartModesAndAdmission(t *testing.T) {
	paths := map[string]SmartSample{
		"responsive": sample("responsive", 32, 50, 12),
		"fast":       sample("fast", 18, 560, 39),
		"blocked":    sample("blocked", 90, 0, -1),
		"dead":       sample("dead", -1, 0, -1),
	}
	var group []model.Profile
	for _, s := range paths {
		group = append(group, s.Profile)
	}
	for _, mode := range []struct {
		speed bool
		want  string
	}{{false, "responsive"}, {true, "fast"}} {
		seen := map[string]int{}
		check := func(_ context.Context, p model.Profile, full bool) SmartSample {
			s := paths[p.ID]
			if full {
				seen[p.ID]++
			} else if !mode.speed {
				s.Result.Mbps = -1
			}
			return s
		}
		ranking := RankSmart(context.Background(), group, mode.speed, map[string]float64{"dead": 100}, "", check, func(int, int) {})
		if len(ranking) != 3 || ranking[0].Profile.ID != mode.want || seen["dead"] != 0 {
			t.Fatal(mode, ranking, seen)
		}
	}
}

func TestCloseRaceAndHysteresis(t *testing.T) {
	a, b := sample("a", 30, 51, 25), sample("b", 30, 51, 26)
	var n int
	check := func(_ context.Context, p model.Profile, full bool) SmartSample {
		if full {
			n++
		}
		if p.ID == "a" {
			return a
		}
		return b
	}
	selectBest := func() string {
		ranks := RankSmart(context.Background(), []model.Profile{a.Profile, b.Profile}, true, nil, "a", check, func(int, int) {})
		return ranks[0].Profile.ID
	}
	if selectBest() != "a" || n != 4 {
		t.Fatal("unnecessary switch or missing confirmation", n)
	}
	b.Result.Mbps = 60
	if selectBest() != "b" || n != 6 {
		t.Fatal("failed to switch to faster tunnel", n)
	}
	a.Result.Mbps = -1
	b.Result.Mbps = .05
	if selectBest() != "b" {
		t.Fatal("missing bandwidth defeated verified transfer")
	}
}

func TestSmartCancellation(t *testing.T) {
	ctx, cancel := context.WithCancel(context.Background())
	defer cancel()
	var work atomic.Int32
	profiles := make([]model.Profile, 24)
	for i := range profiles {
		profiles[i].ID = fmt.Sprint(i)
	}
	result := RankSmart(ctx, profiles, false, nil, "", func(ctx context.Context, p model.Profile, full bool) SmartSample {
		work.Add(1)
		cancel()
		return sample(p.ID, 25, 30, 10)
	}, func(int, int) {})
	if len(result) != 0 || work.Load() > 4 {
		t.Fatal("continued after stop")
	}
}

func TestBoundedScreeningAndActiveReserve(t *testing.T) {
	rows := make([]model.Profile, 40)
	for i := range rows {
		rows[i] = model.Profile{ID: fmt.Sprint(i), Host: fmt.Sprint(i % 10)}
	}
	var pings atomic.Int32
	var fullTests int
	probe := func(_ context.Context, p model.Profile, full bool) SmartSample {
		if full {
			fullTests++
		} else {
			pings.Add(1)
		}
		if p.ID == "39" {
			return sample(p.ID, 170, 250, 1)
		}
		return sample(p.ID, 40, 52, 10)
	}
	ranked := RankSmart(context.Background(), rows, false, nil, "39", probe, func(int, int) {})
	if pings.Load() != 12 || fullTests != 5 {
		t.Fatal(pings.Load(), fullTests)
	}
	if len(ranked) == 0 || ranked[0].Profile.ID == "39" {
		t.Fatal("kept slow active tunnel")
	}
	found := false
	for _, s := range ranked {
		if s.Profile.ID == "39" {
			found = true
		}
	}
	if !found {
		t.Fatal("missing active reserve")
	}
}

func TestSmartCancellationInTransferQueue(t *testing.T) {
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	gate := make(chan struct{}, 1)
	gate <- struct{}{}
	client := proxyClient(1, time.Millisecond)
	defer client.CloseIdleConnections()
	if s := smartEndpoints(ctx, model.Profile{ID: "x"}, 1, client, nil, nil, 131072, time.Second, false, true, gate); s.valid() {
		t.Fatal("cancelled tunnel selected")
	}
}

func TestSmartTunnelLoopback(t *testing.T) {
	if os.Getenv("XENET_TEST_CORE") != "1" {
		t.Skip("requires local Xray executable")
	}
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		switch r.URL.Path {
		case "/ping":
			time.Sleep(10 * time.Millisecond)
			w.WriteHeader(204)
		case "/denied":
			w.WriteHeader(403)
		default:
			w.Header().Set("Content-Type", "application/octet-stream")
			w.WriteHeader(200)
			w.(http.Flusher).Flush()
			for i := 0; i < 8; i++ {
				time.Sleep(19 * time.Millisecond)
				if _, err := w.Write(make([]byte, 16384)); err != nil {
					return
				}
				w.(http.Flusher).Flush()
			}
		}
	}))
	defer server.Close()
	p := model.Profile{ID: "loopback", Host: "127.0.0.1", Outbounds: `[{"protocol":"freedom","settings":{}}]`}
	inst, err := core.Start(p, model.DefaultOptions(), false, true)
	if err != nil {
		t.Fatal(err)
	}
	defer inst.Stop()
	ctx, cancel := context.WithTimeout(context.Background(), 6*time.Second)
	defer cancel()
	client := proxyClient(inst.HTTPPort, 2*time.Second)
	defer client.CloseIdleConnections()
	ping, blocked, body := server.URL+"/ping", server.URL+"/denied", server.URL+"/body"
	s := probeEndpoints(ctx, p, inst.HTTPPort, client, []string{blocked, ping}, []string{blocked, body}, 128<<10, time.Second, true)
	if !s.valid() || s.Result.Mbps <= 0 || s.Loaded <= 0 || s.Result.Bytes != 128<<10 {
		t.Fatal(s)
	}
	if verifyEndpoints(ctx, inst.HTTPPort, client, []string{blocked}, []string{blocked}) {
		t.Fatal("403 response counted as connected")
	}
	if !verifyEndpoints(ctx, inst.HTTPPort, client, []string{blocked}, []string{body}) {
		t.Fatal("binary verification failed")
	}
	t.Logf("verified through Xray, idle %d ms, loaded %d ms, %.2f Mbps", s.Result.Ping, s.Loaded, s.Result.Mbps)
}
