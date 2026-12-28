package nettest

import (
	"context"
	"fmt"
	"math"
	"math/rand/v2"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"strconv"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"app.xenet.desktop/internal/model"
)

// Optional loopback comparison: XENET_COMPARE=1 go test -run TestSmartComparison -v
// These are shaped HTTP fixtures, not a live VPN or a maximum line-rate measurement.
func TestSmartComparison(t *testing.T) {
	if testing.Short() || os.Getenv("XENET_COMPARE") != "1" {
		t.Skip("opt-in loopback timing test")
	}
	type path struct{ idle, busy, rate int }
	cases := []struct {
		name         string
		paths        []path
		daily, speed int
	}{
		{"steady", []path{{22, 30, 18}, {31, 43, 12}, {42, 65, 10}, {52, 95, 8}, {64, 100, 6}, {73, 102, 5}, {85, 110, 4}, {98, 120, 4}}, 0, 0},
		{"queue", []path{{16, 245, 30}, {28, 39, 14}, {43, 75, 8}, {51, 83, 9}, {64, 110, 7}, {72, 92, 6}, {89, 140, 5}, {99, 125, 5}}, 1, 0},
		{"distant", []path{{18, 32, 14}, {29, 52, 10}, {38, 70, 6}, {49, 92, 5}, {60, 111, 8}, {74, 130, 6}, {85, 125, 32}, {99, 139, 7}}, 0, 6},
		{"burst", []path{{18, 350, 28}, {28, 52, 11}, {38, 104, 8}, {53, 122, 4}, {62, 85, 6}, {72, 100, 6}, {87, 148, 5}, {95, 180, 4}}, 1, 0},
		{"filtered", []path{{21, 27, -1}, {86, 290, 2}, {94, 161, 3}, {100, 265, 1}, {107, 243, 1}, {115, 310, 1}, {136, 295, 2}, {145, 320, 1}}, 0, 2},
		{"uniform", []path{{18, 40, 9}, {25, 36, 22}, {37, 95, 8}, {55, 100, 6}, {73, 108, 5}, {78, 115, 8}, {92, 138, 4}, {110, 165, 5}}, 1, 1},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			var profiles []model.Profile
			var ports []int
			var bytes atomic.Int64
			for i, link := range c.paths {
				var downloading atomic.Bool
				server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
					if r.URL.Path == "/ping" {
						ms := link.idle
						if downloading.Load() {
							ms = link.busy
						}
						time.Sleep(time.Duration(ms) * time.Millisecond)
						w.WriteHeader(204)
						return
					}
					time.Sleep(time.Duration(link.idle) * time.Millisecond)
					if link.rate < 0 {
						w.WriteHeader(403)
						return
					}
					downloading.Store(true)
					defer downloading.Store(false)
					w.Header().Set("Content-Type", "application/octet-stream")
					w.WriteHeader(200)
					w.(http.Flusher).Flush()
					data := make([]byte, 16<<10)
					start := time.Now()
					for sent := 0; sent < 2<<20; sent += len(data) {
						target := start.Add(time.Duration(int64(sent+len(data)) * 8000 / int64(link.rate)))
						select {
						case <-r.Context().Done():
							return
						case <-time.After(time.Until(target)):
						}
						if _, err := w.Write(data); err != nil {
							return
						}
						bytes.Add(int64(len(data)))
						w.(http.Flusher).Flush()
					}
				}))
				defer server.Close()
				ports = append(ports, server.Listener.Addr().(*net.TCPAddr).Port)
				profiles = append(profiles, model.Profile{ID: strconv.Itoa(i), Host: strconv.Itoa(i)})
			}
			ctx := context.Background()
			ping := "http://local.invalid/ping"
			url := "http://local.invalid/file"
			report := func(mode, id string, since time.Time) {
				n, _ := strconv.Atoi(id)
				link := c.paths[n]
				t.Logf("%s %s %.3fs %.2fMiB id=%s loaded=%d rate=%d", c.name, mode, time.Since(since).Seconds(), float64(bytes.Swap(0))/(1<<20), id, link.busy, link.rate)
			}
			// The v1.7.4 schedule: three startup/ping workers and one 1 MiB / two-second sample per profile.
			jobs := make(chan model.Profile, len(profiles))
			for _, p := range profiles {
				jobs <- p
			}
			close(jobs)
			gate := make(chan struct{}, 1)
			results := map[string]model.TestResult{}
			var mu sync.Mutex
			var wg sync.WaitGroup
			start := time.Now()
			for i := 0; i < 3; i++ {
				wg.Add(1)
				go func() {
					defer wg.Done()
					for p := range jobs {
						n, _ := strconv.Atoi(p.ID)
						client := proxyClient(ports[n], 2*time.Second)
						probeOnce(ctx, client, ping)
						ms, _ := probeOnce(ctx, client, ping)
						client.CloseIdleConnections()
						gate <- struct{}{}
						r := downloadResult(ctx, p.ID, ports[n], ms, url, url, 1<<20, 2*time.Second)
						<-gate
						mu.Lock()
						results[p.ID] = r
						mu.Unlock()
					}
				}()
			}
			wg.Wait()
			report("1.7.4", PickBest(profiles, results).ID, start)
			for _, speed := range []bool{false, true} {
				start = time.Now()
				gate := make(chan struct{}, 1)
				probe := func(ctx context.Context, p model.Profile, full bool) SmartSample {
					n, _ := strconv.Atoi(p.ID)
					client := proxyClient(ports[n], 2*time.Second)
					defer client.CloseIdleConnections()
					limit, duration := int64(512<<10), 1100*time.Millisecond
					if speed {
						limit, duration = 1536<<10, 2*time.Second
					}
					return smartEndpoints(ctx, p, ports[n], client, []string{ping}, []string{url, url}, limit, duration, full, speed, gate)
				}
				ranked := RankSmart(ctx, profiles, speed, nil, "", probe, func(int, int) {})
				if len(ranked) == 0 {
					t.Fatal("empty ranking")
				}
				report(fmt.Sprintf("speed=%v", speed), ranked[0].Profile.ID, start)
				expected := c.daily
				if speed {
					expected = c.speed
				}
				if ranked[0].Profile.ID != strconv.Itoa(expected) {
					t.Logf("target missed, wanted %d", expected)
				}
			}
		})
	}
}

// An independent hold-out: choose the fastest small response under load or the
// fastest bulk transfer. The reference targets do not use the selector's scoring formula.
func TestSmartHoldout(t *testing.T) {
	if testing.Short() || os.Getenv("XENET_COMPARE") != "1" {
		t.Skip("opt-in decision benchmark")
	}
	rng := rand.New(rand.NewPCG(174, 1))
	const groups = 100
	var hits [3][2]int
	var regret [3][2]float64
	for group := 0; group < groups; group++ {
		var profiles []model.Profile
		paths := map[string]SmartSample{}
		old := map[string]model.TestResult{}
		latency := map[string]float64{}
		smallest, highest := math.Inf(1), 0.0
		for i := 0; i < 8; i++ {
			id := strconv.Itoa(i)
			idle := int64(20 + rng.IntN(181))
			load := idle + int64(rng.IntN(401))
			rate := float64(3 + rng.IntN(58))
			s := SmartSample{Profile: model.Profile{ID: id, Host: id}, Result: model.TestResult{ID: id, Kind: "real", Ping: idle, Mbps: rate}, Loaded: load}
			profiles = append(profiles, s.Profile)
			paths[id] = s
			old[id] = s.Result
			latency[id] = float64(load) + 65536*.008/rate
			smallest = min(smallest, latency[id])
			highest = max(highest, rate)
		}
		observe := func(mode int, id string) {
			delta := [2]float64{latency[id]/smallest - 1, 1 - paths[id].Result.Mbps/highest}
			for goal, diff := range delta {
				if diff == 0 {
					hits[mode][goal]++
				}
				regret[mode][goal] += diff / groups
			}
		}
		observe(0, PickBest(profiles, old).ID)
		for _, speed := range []bool{false, true} {
			check := func(_ context.Context, p model.Profile, full bool) SmartSample {
				s := paths[p.ID]
				if !full {
					s.Loaded = 0
					if !speed {
						s.Result.Mbps = -1
					}
				}
				return s
			}
			ranks := RankSmart(context.Background(), profiles, speed, nil, "", check, func(int, int) {})
			if len(ranks) == 0 {
				t.Fatal(group)
			}
			n := 1
			if speed {
				n = 2
			}
			observe(n, ranks[0].Profile.ID)
		}
	}
	for m, label := range []string{"1.7.4", "daily", "speed"} {
		t.Logf("method %s matches %v/100 average relative gap %.3f %.3f", label, hits[m], regret[m][0], regret[m][1])
	}
}
