package main

import (
	"context"
	"crypto/sha256"
	"errors"
	"fmt"
	"time"

	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/nettest"
	"app.xenet.desktop/internal/sysnet"
)

func (a *App) ConnectBest(scope string) error { return a.SmartConnect(scope, "daily") }

// SmartConnect keeps the current engine and recovery watcher alive during comparisons.
func (a *App) SmartConnect(scope, mode string) error {
	if mode != "daily" && mode != "speed" {
		return errors.New("BAD_OPTIONS")
	}
	a.lifecycle.Lock()
	defer a.lifecycle.Unlock()
	profiles, opts := a.scopedProfiles(scope)
	if len(profiles) == 0 {
		return errors.New("NO_PROFILE")
	}
	if opts.Mode == "tun" && !sysnet.GetTunStatus().Ready {
		return errors.New("TUN_PERMISSION_REQUIRED")
	}
	a.mu.Lock()
	if a.state != "idle" && a.state != "connected" {
		a.mu.Unlock()
		return errors.New("BUSY")
	}
	ctx, cancel := context.WithCancel(context.Background())
	a.smartCancel = cancel
	id, port := "", 0
	if a.engine != nil {
		id = a.activeID
		port = a.engine.HTTPPort
	}
	a.kind = "smart"
	a.state = "testing"
	a.done = 0
	a.total = len(profiles)
	a.lastErr = ""
	a.mu.Unlock()
	a.emit()
	go func() {
		defer cancel()
		if port == 0 {
			// Leave time for the server comparison even on a slow network.
			origin, stop := context.WithTimeout(ctx, 1500*time.Millisecond)
			a.locateSource(origin)
			stop()
		}
		a.selectTunnel(ctx, cancel, profiles, opts, mode, id, port)
	}()
	return nil
}

func (a *App) selectTunnel(ctx context.Context, cancel context.CancelFunc, profiles []model.Profile, opts model.ConnectionOptions, mode, current string, port int) {
	link := linkState()
	speed := mode == "speed"
	key := func(p model.Profile) string {
		return fmt.Sprintf("%x", sha256.Sum256([]byte(link+"\x00"+mode+"\x00"+p.ID+"\x00"+p.Outbounds)))
	}
	now := time.Now().UnixMilli()
	old := a.store.Load().SmartHistory
	history := map[string]float64{}
	for _, p := range profiles {
		if entry, ok := old[key(p)]; ok && link != "" {
			age := time.Duration(now-entry.At) * time.Millisecond
			if age >= 0 && age < 24*time.Hour {
				history[p.ID] = entry.Score / (1 + age.Hours()/4)
			}
		}
	}
	progress := func(done, total int) {
		a.mu.Lock()
		if ctx.Err() == nil {
			a.done = done
			a.total = total
		}
		a.mu.Unlock()
		if ctx.Err() == nil {
			a.emit()
		}
	}
	gate := make(chan struct{}, 1)
	check := func(ctx context.Context, p model.Profile, full bool) nettest.SmartSample {
		activePort := 0
		if p.ID == current {
			activePort = port
		}
		return nettest.SmartProbe(ctx, p, opts, full, speed, activePort, gate)
	}
	ranked := nettest.RankSmart(ctx, profiles, speed, history, current, check, progress)
	if ctx.Err() != nil {
		return
	}
	if link != "" && link != linkState() {
		a.lifecycle.Lock()
		if ctx.Err() == nil {
			a.finishSmart("NETWORK_CHANGED")
		}
		a.lifecycle.Unlock()
		return
	}
	if len(ranked) > 0 {
		_, _ = a.store.Update(func(d *model.StoreData) error {
			if d.SmartHistory == nil {
				d.SmartHistory = map[string]model.SmartHistory{}
			}
			for k, v := range d.SmartHistory {
				if now-v.At > 86400000 {
					delete(d.SmartHistory, k)
				}
			}
			for _, s := range ranked {
				if s.Result.Kind != "real" {
					continue
				}
				s.Result.Loaded = max(0, s.Loaded)
				d.Results[s.Profile.ID] = s.Result
				_, exists := d.SmartHistory[key(s.Profile)]
				if link != "" && (exists || len(d.SmartHistory) < 400) {
					d.SmartHistory[key(s.Profile)] = model.SmartHistory{Score: s.Score(speed), At: now}
				}
			}
			return nil
		})
	}
	a.lifecycle.Lock()
	defer a.lifecycle.Unlock()
	if ctx.Err() != nil {
		return
	}
	a.mu.Lock()
	a.smartCancel = nil
	a.mu.Unlock()
	for _, s := range ranked {
		p := s.Profile
		if ctx.Err() != nil {
			return
		}
		if p.ID == current && a.engine != nil {
			if nettest.VerifyTunnel(ctx, port, opts.PingURL) {
				a.finishSmart("")
				return
			}
			continue
		}
		if a.engine != nil || a.restoreProxy != nil {
			if a.disconnectLocked() != nil {
				return
			}
		}
		a.mu.Lock()
		a.taskCancel = cancel
		a.state = "starting"
		a.kind = "smart"
		a.activeID = p.ID
		a.activeName = p.Name
		a.mu.Unlock()
		a.emit()
		// Allow Stop to cancel startup/verification without waiting on the lifecycle lock.
		a.lifecycle.Unlock()
		inst, err := core.Start(p, opts, opts.Mode == "tun", true)
		if err == nil && !nettest.VerifyTunnel(ctx, inst.HTTPPort, opts.PingURL) {
			inst.Stop()
			err = errors.New("UNREACHABLE")
		}
		a.lifecycle.Lock()
		if ctx.Err() != nil {
			if err == nil {
				inst.Stop()
			}
			return
		}
		if err != nil {
			continue
		}
		if err = a.attachTunnel(inst, nil, p, opts, &recovery{}, opts.Mode == "tun"); err != nil {
			if err.Error() == "PROXY_SETUP_FAILED" {
				return
			}
			continue
		}
		_, _ = a.store.Update(func(d *model.StoreData) error { d.Selected = p.ID; return nil })
		a.emit()
		return
	}
	a.finishSmart("NO_WORKING_SERVER")
}

func (a *App) finishSmart(message string) {
	a.mu.Lock()
	a.smartCancel = nil
	a.lastErr = message
	if a.engine != nil {
		a.state = "connected"
		a.kind = "vpn"
	} else {
		a.state = "idle"
		a.kind = ""
		a.activeID = ""
		a.activeName = ""
		a.taskCancel = nil
	}
	a.mu.Unlock()
	a.emit()
}
