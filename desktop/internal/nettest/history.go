package nettest

import (
	"app.xenet.desktop/internal/model"
	"math"
	"sort"
	"time"
)

type HistoryPlan struct {
	Bias  map[string]float64
	First int
}
type record struct {
	sum, weight float64
	last        int64
}

func MakePlan(profiles []model.Profile, d model.StoreData, network string, now int64) HistoryPlan {
	plan := HistoryPlan{map[string]float64{}, len(profiles)}
	if d.Options.DisableLearning {
		return plan
	}
	stats := map[string]record{}
	for _, o := range d.History {
		if (!d.Options.SharedHistory && o.Network != network) || o.At > now || now-o.At >= model.HistoryWindow.Milliseconds() {
			continue
		}
		weight := math.Exp2(-float64(now-o.At) / float64((48 * time.Hour).Milliseconds()))
		value := -130.0
		switch o.Event {
		case "test":
			value = max(-110, min(80, 65+qualityScore(model.TestResult{Ping: o.Ping, Mbps: o.Mbps, Jitter: o.Jitter, Loss: o.Loss, Samples: 1})/3))
		case "session":
			value = 15 + min(55, float64(o.Seconds)/10)
		case "drop":
			value = -115 + min(60, float64(o.Seconds)/20)
		case "failure":
		default:
			continue
		}
		s := stats[o.Server]
		s.sum += value * weight
		s.weight += weight
		s.last = max(s.last, o.At)
		stats[o.Server] = s
	}
	last := map[string]int64{}
	known := 0
	for _, p := range profiles {
		s := stats[model.ServerKey(p)]
		if s.weight > 0 {
			plan.Bias[p.ID] = s.sum / (s.weight + 0.5)
			last[p.ID] = s.last
			if now-s.last < (24*time.Hour).Milliseconds() && plan.Bias[p.ID] > 0 {
				known++
			}
		}
	}
	if known < 2 || len(profiles) <= 3 {
		return plan
	}
	sort.SliceStable(profiles, func(i, j int) bool { return plan.Bias[profiles[i].ID] > plan.Bias[profiles[j].ID] })
	// Reserve a slot for a new or least recently sampled candidate.
	oldest := 2
	for i := 3; i < len(profiles); i++ {
		if last[profiles[i].ID] < last[profiles[oldest].ID] {
			oldest = i
		}
	}
	profiles[2], profiles[oldest] = profiles[oldest], profiles[2]
	plan.First = 3
	return plan
}
func (plan HistoryPlan) Enough(results map[string]model.TestResult) bool {
	for _, r := range results {
		if r.Error == "" && r.Ping >= 0 && r.Ping < 600 && r.Mbps > 0 && (r.Samples == 0 || r.Loss < 40) {
			return true
		}
	}
	return false
}
