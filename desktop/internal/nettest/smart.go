package nettest

import (
	"context"
	"math"
	"math/rand/v2"
	"sort"
	"strings"
	"time"

	"app.xenet.desktop/internal/model"
)

// SmartSample keeps the latency measured during the transfer separate from idle ping.
type SmartSample struct {
	Profile  model.Profile
	Result   model.TestResult
	Loaded   int64
	Failures int
}

func (s SmartSample) valid() bool { return s.Result.Error == "" && s.Result.Ping > 0 }

// A missing sample is uncertain. Only a verified ping can earn a fallback score.
func (s SmartSample) Score(speed bool) float64 {
	if !s.valid() {
		return 0
	}
	r := s.Result
	p := float64(r.Ping)
	load := float64(max(0, s.Loaded-r.Ping))
	stability := 1 / (1 + float64(s.Failures)*.45)
	if s.Loaded < 0 {
		// A probe that outlives the body gives us only a lower bound on delay.
		if r.Mbps > 0 {
			load = max(0, float64(r.Bytes)*.008/r.Mbps-p)
		}
		stability *= .8
	}
	if speed {
		if r.Mbps <= 0 {
			return stability / (1 + p/200)
		}
		return r.Mbps * stability / (1 + p/3000 + load/4000)
	}
	bandwidth := .58
	if r.Mbps > 0 {
		bandwidth = .28 + .72*min(1, math.Log1p(r.Mbps)/math.Log(13))
	}
	return bandwidth * stability / (1 + p/180 + load/220)
}

func order(samples []SmartSample, speed bool) {
	sort.SliceStable(samples, func(i, j int) bool {
		a, b := samples[i], samples[j]
		if speed && (a.Result.Mbps > 0) != (b.Result.Mbps > 0) {
			return a.Result.Mbps > 0
		}
		return a.Score(speed) > b.Score(speed)
	})
}

func closeRace(s []SmartSample, speed bool) bool {
	return len(s) > 1 && (!speed || (s[0].Result.Mbps > 0) == (s[1].Result.Mbps > 0)) && s[1].Score(speed) >= .90*s[0].Score(speed)
}

// RankSmart samples diverse paths in waves. Past scores affect admission only.
func RankSmart(ctx context.Context, profiles []model.Profile, speed bool, history map[string]float64, current string,
	probe func(context.Context, model.Profile, bool) SmartSample, progress func(int, int)) []SmartSample {
	var first, rest []model.Profile
	hosts := map[string]bool{}
	queue := append([]model.Profile(nil), profiles...)
	rand.Shuffle(len(queue), func(i, j int) { queue[i], queue[j] = queue[j], queue[i] })
	sort.SliceStable(queue, func(i, j int) bool { return history[queue[i].ID] > history[queue[j].ID] })
	for _, p := range queue {
		host := strings.ToLower(p.Host)
		if hosts[host] && p.ID != current {
			rest = append(rest, p)
		} else {
			first = append(first, p)
			hosts[host] = true
		}
	}
	queue = append(first, rest...)
	// Keep a previous winner in scope, and rotate new candidates between searches.
	for i, p := range queue {
		if p.ID == current {
			queue[0], queue[i] = p, queue[0]
			break
		}
	}
	var live []SmartSample
	checked := 0
	for len(queue) > 0 {
		n := min(4, len(queue))
		batch := make(chan SmartSample, n)
		for i, p := range queue[:n] {
			go func(i int, p model.Profile) {
				select {
				case <-ctx.Done():
					return
				case <-time.After(time.Duration(i) * 60 * time.Millisecond):
				}
				batch <- probe(ctx, p, false)
			}(i, p)
		}
		queue = queue[n:]
		for i := 0; i < n; i++ {
			select {
			case <-ctx.Done():
				return nil
			case s := <-batch:
				checked++
				if s.valid() {
					live = append(live, s)
				}
				progress(checked, len(profiles))
			}
		}
		sort.SliceStable(live, func(i, j int) bool { return live[i].Result.Ping < live[j].Result.Ping })
		if len(live) == 0 {
			continue
		}
		clear := len(live) >= 3 && live[0].Result.Ping < 300 && live[1].Result.Ping > live[0].Result.Ping*13/10
		warm := history[live[0].Profile.ID] > 0 && clear
		if speed {
			order(live, true)
			clear = len(live) >= 3 && live[0].Result.Mbps > 0 && live[0].Score(true) > 1.3*live[1].Score(true)
			warm = history[live[0].Profile.ID] > 0 && clear
		}
		if warm || checked >= 12 && !speed || checked >= 20 || checked >= 8 && clear && !speed || checked >= 12 && clear && speed {
			break
		}
	}
	if len(live) == 0 {
		return nil
	}
	if speed {
		order(live, true)
	}
	finalists := append([]SmartSample(nil), live[:min(2, len(live))]...)
	if len(live) > 2 {
		extra := live[2]
		for _, s := range live[2:] {
			if s.Profile.ID == current || history[s.Profile.ID] > history[extra.Profile.ID] {
				extra = s
			}
			if s.Profile.ID == current {
				break
			}
		}
		finalists = append(finalists, extra)
	}
	var ranked []SmartSample
	for i, s := range finalists {
		if ctx.Err() != nil {
			return nil
		}
		r := probe(ctx, s.Profile, true)
		if r.valid() {
			ranked = append(ranked, r)
		}
		progress(i+1, len(finalists))
	}
	order(ranked, speed)
	if closeRace(ranked, speed) {
		// Reverse the order to reduce the advantage of going first on a changing link.
		for i := 1; i >= 0; i-- {
			if ctx.Err() != nil {
				return nil
			}
			a := ranked[i]
			b := probe(ctx, a.Profile, true)
			if !b.valid() {
				a.Failures++
				ranked[i] = a
				continue
			}
			b.Result.Ping = (a.Result.Ping + b.Result.Ping) / 2
			if a.Result.Mbps > 0 && b.Result.Mbps > 0 {
				b.Result.Mbps = 2 / (1/a.Result.Mbps + 1/b.Result.Mbps)
			} else if a.Result.Mbps > 0 {
				b.Result.Mbps = a.Result.Mbps
				b.Result.Bytes = a.Result.Bytes
				b.Failures++
			}
			if a.Result.Mbps <= 0 && b.Result.Mbps > 0 {
				b.Failures++
			}
			b.Loaded = max(a.Loaded, b.Loaded)
			b.Failures += a.Failures
			ranked[i] = b
		}
		order(ranked, speed)
	}
	for i, s := range ranked {
		if s.Profile.ID == current && s.Score(speed) >= .90*ranked[0].Score(speed) && (!speed || s.Result.Mbps > 0 || ranked[0].Result.Mbps <= 0) {
			ranked[0], ranked[i] = s, ranked[0]
			break
		}
	}
	// Keep fresh ping-only reserves if finalists fail during full tunnel startup.
	for _, s := range live {
		found := false
		for _, f := range finalists {
			if f.Profile.ID == s.Profile.ID {
				found = true
				break
			}
		}
		if !found {
			ranked = append(ranked, s)
		}
	}
	return ranked
}
