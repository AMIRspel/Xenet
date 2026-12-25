package main

import (
	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/nettest"
	"context"
	"net"
	"sort"
	"strconv"
	"strings"
	"time"
)

// Only the current watcher owns these counters. A new manual connection resets them.
type recovery struct {
	misses, restarts int
	conservative     bool
}

func (r *recovery) runtimeOptions(o model.ConnectionOptions) model.ConnectionOptions {
	if r.conservative && o.Mode == "tun" && (o.MTUMode == "auto" || o.MTUMode == "" && o.MTU == 1400) {
		o.MTUMode = "manual"
		o.MTU = 1280
	}
	return o
}

func (r *recovery) sample(ok bool) bool {
	if ok {
		r.misses = 0
		r.restarts = 0
		return false
	}
	r.misses++
	return r.misses >= 3 && r.restarts == 0
}

// Compare local addresses in memory. Ignore our TUN and link-local addresses.
func linkState() string {
	ifaces, _ := net.Interfaces()
	var ips []string
	for _, iface := range ifaces {
		if iface.Flags&net.FlagUp == 0 || iface.Flags&net.FlagLoopback != 0 || strings.EqualFold(iface.Name, "xenet0") {
			continue
		}
		addresses, _ := iface.Addrs()
		for _, addr := range addresses {
			if n, ok := addr.(*net.IPNet); ok && n.IP.IsGlobalUnicast() {
				ips = append(ips, iface.Name+"/"+strconv.Itoa(iface.MTU)+"/"+n.String())
			}
		}
	}
	sort.Strings(ips)
	return strings.Join(ips, ",")
}
func (a *App) watch(ctx context.Context, inst *core.Instance, p model.Profile, opts model.ConnectionOptions, h *recovery) {
	tick := time.NewTicker(2 * time.Second)
	defer tick.Stop()
	link := linkState()
	candidate := link
	next := time.Now().Add(25 * time.Second)
	for {
		select {
		case <-ctx.Done():
			return
		case <-tick.C:
		}
		if !inst.Alive() {
			break
		}
		current := linkState()
		if current != candidate {
			candidate = current
			continue
		}
		if current != link {
			link = current
			if current != "" {
				next = time.Now()
				h.misses = 0
				h.restarts = 0
				h.conservative = false
			}
		}
		if current == "" || time.Now().Before(next) {
			continue
		}
		ok := nettest.Healthy(ctx, inst.HTTPPort, opts.PingURL)
		if ctx.Err() != nil {
			return
		}
		if h.sample(ok) {
			h.conservative = true
			break
		}
		delay := 60 * time.Second
		if !ok && h.restarts == 0 {
			delay = 10 * time.Second
		}
		next = time.Now().Add(delay)
	}
	// Avoid a restart loop when both health endpoints are blocked or the core crashes repeatedly.
	a.lifecycle.Lock()
	if ctx.Err() != nil || a.engine != inst {
		a.lifecycle.Unlock()
		return
	}
	if h.restarts >= 3 {
		_ = a.disconnectLocked()
		a.lifecycle.Unlock()
		return
	}
	h.restarts++
	h.misses = 0
	id := a.recoveryID
	a.lifecycle.Unlock()
	for attempt := 0; attempt < 5; attempt++ {
		// Waiting for an interface should not consume the reconnect budget.
		time.Sleep(time.Second << attempt)
		for linkState() == "" {
			a.lifecycle.Lock()
			stale := a.recoveryID != id
			a.lifecycle.Unlock()
			if stale {
				return
			}
			time.Sleep(2 * time.Second)
		}
		a.lifecycle.Lock()
		if a.recoveryID != id {
			a.lifecycle.Unlock()
			return
		}
		err := a.launch(p, opts, h)
		id = a.recoveryID
		if err != nil && attempt < 4 && err.Error() != "PROXY_RESTORE_FAILED" {
			a.mu.Lock()
			a.state = "starting"
			a.kind = "vpn"
			a.activeID = p.ID
			a.activeName = p.Name
			a.mu.Unlock()
			a.emit()
			a.lifecycle.Unlock()
			continue
		}
		a.lifecycle.Unlock()
		return
	}
}
