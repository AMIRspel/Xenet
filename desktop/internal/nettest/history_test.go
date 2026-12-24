package nettest

import (
	"app.xenet.desktop/internal/model"
	"testing"
	"time"
)

func TestLearning(t *testing.T) {
	now := time.Now().UnixMilli()
	p := []model.Profile{{ID: "a", Outbounds: "a"}, {ID: "b", Outbounds: "b"}, {ID: "c", Outbounds: "c"}, {ID: "d", Outbounds: "d"}, {ID: "e", Outbounds: "e"}}
	d := model.StoreData{Profiles: p}
	event := func(i int, network, kind string, days int) {
		d.History = append(d.History, model.Observation{Server: model.ServerKey(p[i]), Network: network, Event: kind, At: now - int64(days)*86400000, Seconds: 720})
	}
	event(0, "mobile", "drop", 0)
	event(0, "wifi", "session", 0)
	event(3, "wifi", "session", 0)
	event(1, "wifi", "failure", 6)
	event(4, "wifi", "failure", 7)
	event(2, "wifi", "failure", 0)
	plan := func(network string) HistoryPlan { return MakePlan(append([]model.Profile(nil), p...), d, network, now) }
	wifi := plan("wifi")
	if wifi.Bias["a"] <= 0 || plan("mobile").Bias["a"] >= 0 || plan("new").First != 5 || wifi.First != 3 || wifi.Bias["c"] >= wifi.Bias["b"] || wifi.Bias["e"] != 0 {
		t.Fatal(wifi)
	}
	rows := append([]model.Profile(nil), p...)
	MakePlan(rows, d, "wifi", now)
	if rows[0].ID != "a" || rows[1].ID != "d" || rows[2].ID != "e" {
		t.Fatal(rows)
	}
	results := map[string]model.TestResult{"a": {Ping: 115, Mbps: 10, Samples: 5}, "c": {Ping: 80, Mbps: 10, Samples: 5}}
	if wifi.Best(p, results).ID != "a" || !wifi.Enough(results) {
		t.Fatal("unstable server won")
	}
	results["a"] = model.TestResult{Ping: -1, Error: "TIMEOUT"}
	results["c"] = model.TestResult{Ping: 50, Loss: 80, Samples: 5, Mbps: 10}
	if wifi.Enough(results) || wifi.Best(p, results).ID != "c" {
		t.Fatal("must expand when finalists fail")
	}
	d.Options.SharedHistory = true
	if plan("new").Bias["b"] >= 0 {
		t.Fatal("missing global history")
	}
	d.Options.DisableLearning = true
	if len(plan("wifi").Bias) != 0 {
		t.Fatal("learning disabled")
	}
	d.Profiles = p[1:]
	d.PruneHistory(now)
	if len(d.History) != 3 {
		t.Fatal(d.History)
	}
}
