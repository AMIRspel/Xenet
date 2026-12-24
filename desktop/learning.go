package main

import (
	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
	"time"
)

type sessionSample struct {
	server, network string
	epoch           uint64
	start           time.Time
}

func networkKey(opts model.ConnectionOptions) string {
	if opts.DisableLearning {
		return ""
	}
	if opts.SharedHistory {
		return "shared"
	}
	iface := core.RouteInterface(opts.DNS)
	if iface.Index == 0 {
		return ""
	}
	return model.Fingerprint(networkIdentity(iface))
}
func (a *App) finishSession(event string) {
	s := a.sample
	a.sample = sessionSample{}
	if s.network == "" {
		return
	}
	_, _ = a.store.Update(func(d *model.StoreData) error {
		if !d.Options.DisableLearning && d.HistoryEpoch == s.epoch {
			d.History = append(d.History, model.Observation{At: time.Now().UnixMilli(), Network: s.network, Server: s.server, Event: event, Seconds: int64(time.Since(s.start).Seconds())})
		}
		return nil
	})
}
func (a *App) ClearLearningHistory() error {
	_, err := a.store.Update(func(d *model.StoreData) error {
		d.History = nil
		d.HistoryEpoch++
		return nil
	})
	if err == nil {
		a.emit()
	}
	return err
}
