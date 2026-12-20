package main

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"os"
	"strings"
	"sync"
	"time"

	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/nettest"
	"app.xenet.desktop/internal/parser"
	"app.xenet.desktop/internal/store"
	"app.xenet.desktop/internal/sysnet"
	"app.xenet.desktop/internal/tray"
	wailsrt "github.com/wailsapp/wails/v2/pkg/runtime"
)

// App is the Wails-bound backend controller for Xenet Desktop.
type App struct {
	ctx   context.Context
	store *store.Store

	mu              sync.Mutex
	state           string
	kind            string
	activeID        string
	activeName      string
	connectedAt     int64
	activeTun       bool
	done            int
	total           int
	lastErr         string
	updatingGroupID string
	engine          *core.Instance
	proxyApplied    bool
	taskCancel      context.CancelFunc
	stopAutoSub     chan struct{}
	shutdownOnce    sync.Once
	tray            *tray.Controller
}

func NewApp() *App {
	st, err := store.New()
	if err != nil {
		panic(err)
	}
	return &App{
		store:       st,
		state:       "idle",
		stopAutoSub: make(chan struct{}),
	}
}

func (a *App) startup(ctx context.Context) {
	a.ctx = ctx
	a.tray = tray.Start(tray.Actions{
		OnToggleConnect: func() {
			a.mu.Lock()
			busy := a.state != "idle"
			a.mu.Unlock()
			if busy {
				_ = a.Disconnect()
			} else {
				_ = a.Connect()
			}
		},
		OnToggleMode: func() {
			opts := a.store.Load().Options
			if opts.Mode == "tun" {
				opts.Mode = "proxy"
				_ = a.SaveOptions(opts)
			} else {
				if !sysnet.GetTunStatus().Ready {
					if a.ctx != nil {
						wailsrt.WindowShow(a.ctx)
						wailsrt.WindowUnminimise(a.ctx)
					}
					return
				}
				opts.Mode = "tun"
				_ = a.SaveOptions(opts)
			}
		},
		OnShowWindow: func() {
			if a.ctx != nil {
				wailsrt.WindowShow(a.ctx)
				wailsrt.WindowUnminimise(a.ctx)
			}
		},
		OnQuit: func() {
			a.shutdown(a.ctx)
			if a.ctx != nil {
				wailsrt.Quit(a.ctx)
			}
		},
	})
	go func() {
		time.Sleep(600 * time.Millisecond)
		s := a.GetSnapshot()
		if a.tray != nil {
			a.tray.Update(s.State, s.ActiveName, s.Mode)
		}
	}()
	go a.autoSubLoop()
}

func (a *App) shutdown(ctx context.Context) {
	a.shutdownOnce.Do(func() {
		close(a.stopAutoSub)
		_ = a.Disconnect()
		if a.tray != nil {
			a.tray.Stop()
		}
	})
}

func (a *App) emit() {
	s := a.GetSnapshot()
	if a.tray != nil {
		a.tray.Update(s.State, s.ActiveName, s.Mode)
	}
	if a.ctx == nil {
		return
	}
	wailsrt.EventsEmit(a.ctx, "state", s)
}

// GetSnapshot returns the full current state for the frontend UI.
func (a *App) GetSnapshot() model.AppSnapshot {
	a.mu.Lock()
	state := a.state
	kind := a.kind
	activeID := a.activeID
	activeName := a.activeName
	connectedAt := a.connectedAt
	done := a.done
	total := a.total
	lastErr := a.lastErr
	updatingID := a.updatingGroupID
	httpPort, socksPort := 0, 0
	if a.engine != nil {
		httpPort = a.engine.HTTPPort
		socksPort = a.engine.SocksPort
	}
	a.mu.Unlock()

	data := a.store.Load()
	return model.AppSnapshot{
		State:           state,
		Kind:            kind,
		Mode:            data.Options.Mode,
		ActiveID:        activeID,
		ActiveName:      activeName,
		Done:            done,
		Total:           total,
		Error:           lastErr,
		HTTPPort:        httpPort,
		SocksPort:       socksPort,
		ConnectedAt:     connectedAt,
		Tun:             sysnet.GetTunStatus(),
		Data:            data,
		UpdatingGroupID: updatingID,
	}
}

// GetTunStatus checks whether the OS has granted TUN privileges.
func (a *App) GetTunStatus() model.TunStatus {
	return sysnet.GetTunStatus()
}

// RequestTunPermission triggers the OS-native UAC (Windows) or Polkit (Linux) dialog.
func (a *App) RequestTunPermission() sysnet.RequestResult {
	res := sysnet.RequestTunPermission()
	if res.Granted && !res.Relaunching {
		a.emit()
	}
	if res.Relaunching && a.ctx != nil {
		go func() {
			time.Sleep(400 * time.Millisecond)
			wailsrt.Quit(a.ctx)
		}()
	}
	return res
}

// OpenExternal opens an external URL (Telegram, GitHub) in the user's browser.
func (a *App) OpenExternal(rawURL string) {
	if a.ctx != nil && (strings.HasPrefix(rawURL, "https://") || strings.HasPrefix(rawURL, "http://")) {
		wailsrt.BrowserOpenURL(a.ctx, rawURL)
	}
}

// SelectProfile selects a server profile as active.
func (a *App) SelectProfile(id string) error {
	_, err := a.store.Update(func(d *model.StoreData) error {
		d.Selected = id
		return nil
	})
	a.emit()
	return err
}

// ImportConfigs parses and appends one or more config links / JSONs.
func (a *App) ImportConfigs(raw string) (int, error) {
	rows, err := parser.Batch(raw, "")
	if err != nil {
		return 0, err
	}
	_, err = a.store.Update(func(d *model.StoreData) error {
		d.Profiles = append(d.Profiles, rows...)
		if d.Selected == "" && len(rows) > 0 {
			d.Selected = rows[0].ID
		}
		return nil
	})
	a.emit()
	return len(rows), err
}

// AddOrEditSSH creates a new SSH profile or updates an existing one in place.
func (a *App) AddOrEditSSH(in model.SSHInput) error {
	host := strings.TrimSpace(in.Host)
	user := strings.TrimSpace(in.User)
	if host == "" || user == "" || in.Password == "" {
		return errors.New("Fill in host, username, and password.")
	}
	port := in.Port
	if port <= 0 || port > 65535 {
		port = 22
	}
	name := strings.TrimSpace(in.Name)
	if name == "" {
		name = "SSH · " + host
	}
	set := map[string]any{
		"address":  host,
		"port":     port,
		"user":     user,
		"password": in.Password,
	}
	if sni := strings.TrimSpace(in.SNI); sni != "" {
		set["sni"] = sni
	}
	rawOut, _ := json.Marshal([]map[string]any{{"protocol": "ssh", "tag": "proxy", "settings": set}})

	_, err := a.store.Update(func(d *model.StoreData) error {
		if in.ID != "" {
			for i := range d.Profiles {
				if d.Profiles[i].ID == in.ID {
					d.Profiles[i].Name = name
					d.Profiles[i].Host = host
					d.Profiles[i].Port = port
					d.Profiles[i].Outbounds = string(rawOut)
					delete(d.Results, in.ID)
					return nil
				}
			}
		}
		b := make([]byte, 16)
		_, _ = rand.Read(b)
		p := model.Profile{
			ID:        hex.EncodeToString(b),
			Name:      name,
			Host:      host,
			Port:      port,
			Protocol:  "ssh",
			Outbounds: string(rawOut),
		}
		d.Profiles = append(d.Profiles, p)
		if d.Selected == "" {
			d.Selected = p.ID
		}
		return nil
	})
	a.emit()
	return err
}

// DeleteProfile removes a single server profile.
func (a *App) DeleteProfile(id string) error {
	_, err := a.store.Update(func(d *model.StoreData) error {
		var kept []model.Profile
		for _, p := range d.Profiles {
			if p.ID != id {
				kept = append(kept, p)
			}
		}
		d.Profiles = kept
		delete(d.Results, id)
		return nil
	})
	a.emit()
	return err
}

// DeleteGroup deletes a subscription group (or "manual") and all its servers.
func (a *App) DeleteGroup(groupID string) error {
	_, err := a.store.Update(func(d *model.StoreData) error {
		var kept []model.Profile
		for _, p := range d.Profiles {
			match := (groupID == "manual" && p.Group == "") || (groupID != "manual" && p.Group == groupID)
			if match {
				delete(d.Results, p.ID)
			} else {
				kept = append(kept, p)
			}
		}
		d.Profiles = kept
		if groupID != "manual" {
			var gKept []model.Group
			for _, g := range d.Groups {
				if g.ID != groupID {
					gKept = append(gKept, g)
				}
			}
			d.Groups = gKept
		}
		return nil
	})
	a.emit()
	return err
}

// AddSubscription fetches a new subscription URL and saves its servers.
func (a *App) AddSubscription(name, rawURL string) (int, error) {
	b := make([]byte, 12)
	_, _ = rand.Read(b)
	id := hex.EncodeToString(b)
	trimmedName := strings.TrimSpace(name)
	trimmedURL := strings.TrimSpace(rawURL)
	autoName := trimmedName == ""
	if autoName {
		trimmedName = nettest.AutoSubscriptionName(trimmedURL)
	}
	return a.fetchAndSaveGroup(id, trimmedName, trimmedURL, autoName)
}

// EditSubscription updates an existing subscription's name and/or URL and refreshes its servers.
func (a *App) EditSubscription(groupID, name, rawURL string) (int, error) {
	trimmedName := strings.TrimSpace(name)
	trimmedURL := strings.TrimSpace(rawURL)
	autoName := trimmedName == ""
	if autoName {
		trimmedName = nettest.AutoSubscriptionName(trimmedURL)
	}
	return a.fetchAndSaveGroup(groupID, trimmedName, trimmedURL, autoName)
}

// RefreshSubscription updates an existing subscription group.
func (a *App) RefreshSubscription(groupID string) (int, error) {
	d := a.store.Load()
	for _, g := range d.Groups {
		if g.ID == groupID {
			return a.fetchAndSaveGroup(g.ID, g.Name, g.URL, false)
		}
	}
	return 0, errors.New("GROUP_NOT_FOUND")
}

// ScanQRImageFile opens a native image picker and decodes a QR code from the selected file.
func (a *App) ScanQRImageFile() (string, error) {
	if a.ctx == nil {
		return "", errors.New("NO_WINDOW")
	}
	path, err := wailsrt.OpenFileDialog(a.ctx, wailsrt.OpenDialogOptions{
		Title: "Select QR Code Image",
		Filters: []wailsrt.FileFilter{
			{DisplayName: "Images (*.png, *.jpg, *.jpeg, *.gif)", Pattern: "*.png;*.jpg;*.jpeg;*.gif"},
		},
	})
	if err != nil {
		return "", err
	}
	if strings.TrimSpace(path) == "" {
		return "", nil
	}
	raw, err := os.ReadFile(path)
	if err != nil {
		return "", errors.New("READ_IMAGE_FAILED")
	}
	return nettest.DecodeQRImage(raw)
}

func (a *App) fetchAndSaveGroup(id, name, rawURL string, autoName bool) (int, error) {
	a.mu.Lock()
	if a.updatingGroupID != "" {
		a.mu.Unlock()
		return 0, errors.New("UPDATE_IN_PROGRESS")
	}
	a.updatingGroupID = id
	proxyPort := 0
	if a.state == "connected" && a.engine != nil {
		proxyPort = a.engine.HTTPPort
	}
	a.mu.Unlock()
	a.emit()

	defer func() {
		a.mu.Lock()
		a.updatingGroupID = ""
		a.mu.Unlock()
		a.emit()
	}()

	ctx, cancel := context.WithTimeout(context.Background(), 30*time.Second)
	defer cancel()
	body, meta, err := nettest.FetchSubscription(ctx, rawURL, proxyPort)
	if err != nil {
		return 0, err
	}
	rows, err := parser.Batch(body, id)
	if err != nil {
		return 0, err
	}
	finalName := name
	if autoName && meta.Title != "" {
		finalName = meta.Title
	}
	_, err = a.store.Update(func(d *model.StoreData) error {
		return store.ReplaceGroup(d, id, finalName, rawURL, rows, time.Now().UnixMilli(), meta.Upload, meta.Download, meta.Total, meta.Expire)
	})
	return len(rows), err
}

// SaveOptions persists updated connection & UI settings and auto-applies live when connected.
func (a *App) SaveOptions(opts model.ConnectionOptions) error {
	if opts.Mode != "proxy" && opts.Mode != "tun" {
		opts.Mode = "proxy"
	}
	if opts.MTU < 1280 || opts.MTU > 1500 {
		opts.MTU = 1400
	}
	if opts.DNS == "" {
		opts.DNS = "1.1.1.1"
	}
	prev := a.store.Load().Options
	_, err := a.store.Update(func(d *model.StoreData) error {
		d.Options = opts
		return nil
	})
	a.emit()
	if err != nil {
		return err
	}
	netChanged := prev.Mode != opts.Mode || prev.BypassLan != opts.BypassLan || prev.BypassIran != opts.BypassIran || prev.Sniffing != opts.Sniffing || prev.DomainStrategy != opts.DomainStrategy || prev.TCPFastOpen != opts.TCPFastOpen || prev.Mux != opts.Mux || prev.Concurrency != opts.Concurrency || prev.Fragment != opts.Fragment || prev.FragmentSize != opts.FragmentSize || prev.FragmentDelay != opts.FragmentDelay || prev.MTU != opts.MTU || prev.KeepAlive != opts.KeepAlive || prev.DNS != opts.DNS
	a.mu.Lock()
	wasConnected := a.state == "connected" && a.kind == "vpn"
	a.mu.Unlock()
	if netChanged && wasConnected {
		go func() { _ = a.Connect() }()
	}
	return nil
}

// CopyProfileJSON returns the profile's private outbound JSON for clipboard export.
func (a *App) CopyProfileJSON(id string) (string, error) {
	d := a.store.Load()
	for _, p := range d.Profiles {
		if p.ID == id {
			var outs any
			_ = json.Unmarshal([]byte(p.Outbounds), &outs)
			b, err := json.MarshalIndent(map[string]any{"name": p.Name, "outbounds": outs}, "", "  ")
			if err != nil {
				return "", err
			}
			return string(b), nil
		}
	}
	return "", errors.New("NO_PROFILE")
}

// Connect starts the VPN/Proxy tunnel for the selected profile.
func (a *App) Connect() error {
	d := a.store.Load()
	var target *model.Profile
	for i := range d.Profiles {
		if d.Profiles[i].ID == d.Selected {
			target = &d.Profiles[i]
			break
		}
	}
	if target == nil {
		return errors.New("NO_PROFILE")
	}
	return a.connectProfile(*target, d.Options)
}

func (a *App) connectProfile(p model.Profile, opts model.ConnectionOptions) error {
	_ = a.Disconnect()

	enableTUN := opts.Mode == "tun"
	if enableTUN && !sysnet.GetTunStatus().Ready {
		a.mu.Lock()
		a.lastErr = "TUN_PERMISSION_REQUIRED"
		a.mu.Unlock()
		a.emit()
		return errors.New("TUN_PERMISSION_REQUIRED")
	}

	a.mu.Lock()
	a.state = "starting"
	a.kind = "vpn"
	a.activeID = p.ID
	a.activeName = p.Name
	a.lastErr = ""
	a.mu.Unlock()
	a.emit()

	inst, err := core.Start(p, opts, enableTUN, true)
	if err != nil {
		a.mu.Lock()
		a.state = "idle"
		a.kind = ""
		a.activeID = ""
		a.activeName = ""
		a.lastErr = err.Error()
		a.mu.Unlock()
		a.emit()
		return err
	}

	proxySet := false
	if !enableTUN {
		if err := sysnet.SetSystemProxy(inst.HTTPPort, inst.SocksPort); err == nil {
			proxySet = true
		}
	}

	a.mu.Lock()
	a.engine = inst
	a.proxyApplied = proxySet
	a.activeTun = enableTUN
	a.connectedAt = time.Now().UnixMilli()
	a.state = "connected"
	a.mu.Unlock()
	a.emit()

	// Watch process health
	go func(watched *core.Instance) {
		for watched.Alive() {
			time.Sleep(800 * time.Millisecond)
		}
		a.mu.Lock()
		isCurrent := a.engine == watched
		a.mu.Unlock()
		if isCurrent {
			_ = a.Disconnect()
		}
	}(inst)

	return nil
}

// Disconnect stops any active VPN connection or running test cleanly.
func (a *App) Disconnect() error {
	a.mu.Lock()
	cancel := a.taskCancel
	a.taskCancel = nil
	eng := a.engine
	a.engine = nil
	proxyWasSet := a.proxyApplied
	a.proxyApplied = false
	a.state = "stopping"
	a.mu.Unlock()
	a.emit()

	if cancel != nil {
		cancel()
	}
	if proxyWasSet {
		_ = sysnet.ClearSystemProxy()
	}
	if eng != nil {
		eng.Stop()
	}

	a.mu.Lock()
	a.state = "idle"
	a.kind = ""
	a.activeID = ""
	a.activeName = ""
	a.connectedAt = 0
	a.activeTun = false
	a.done = 0
	a.total = 0
	a.mu.Unlock()
	a.emit()
	return nil
}

func (a *App) scopedProfiles(scope string) ([]model.Profile, model.ConnectionOptions) {
	d := a.store.Load()
	var target []model.Profile
	for _, p := range d.Profiles {
		if scope == "" || p.Group == scope || (scope == "manual" && p.Group == "") {
			target = append(target, p)
		}
	}
	return target, d.Options
}

// StartPing runs 5x parallel real HTTP proxy pings on all servers in scope.
func (a *App) StartPing(scope string) error {
	target, opts := a.scopedProfiles(scope)
	if len(target) == 0 {
		return errors.New("NO_PROFILE")
	}
	_ = a.Disconnect()

	ctx, cancel := context.WithCancel(context.Background())
	a.mu.Lock()
	a.state = "testing"
	a.kind = "ping"
	a.done = 0
	a.total = len(target)
	a.lastErr = ""
	a.taskCancel = cancel
	a.mu.Unlock()
	a.emit()

	go func() {
		defer func() {
			a.mu.Lock()
			if a.kind == "ping" {
				a.state = "idle"
				a.kind = ""
				a.taskCancel = nil
			}
			a.mu.Unlock()
			a.emit()
		}()

		jobs := make(chan model.Profile, len(target))
		for _, p := range target {
			jobs <- p
		}
		close(jobs)

		workers := 5
		if len(target) < workers {
			workers = len(target)
		}
		var wg sync.WaitGroup
		for w := 0; w < workers; w++ {
			wg.Add(1)
			go func() {
				defer wg.Done()
				for p := range jobs {
					if ctx.Err() != nil {
						return
					}
					res := nettest.PingProfile(ctx, p, opts)
					if ctx.Err() != nil {
						return
					}
					_, _ = a.store.Update(func(d *model.StoreData) error {
						d.Results[p.ID] = res
						return nil
					})
					a.mu.Lock()
					a.done++
					a.mu.Unlock()
					a.emit()
				}
			}()
		}
		wg.Wait()
	}()
	return nil
}

// StartRealTest measures real latency + download speed sequentially on all servers in scope.
func (a *App) StartRealTest(scope string) error {
	return a.runRealOrSmart(scope, false)
}

// SmartConnect runs Real Test on all servers in scope and automatically connects to the fastest server.
func (a *App) SmartConnect(scope string) error {
	return a.runRealOrSmart(scope, true)
}

func (a *App) runRealOrSmart(scope string, autoConnect bool) error {
	target, opts := a.scopedProfiles(scope)
	if len(target) == 0 {
		return errors.New("NO_PROFILE")
	}
	_ = a.Disconnect()

	kind := "real"
	if autoConnect {
		kind = "smart"
	}

	ctx, cancel := context.WithCancel(context.Background())
	a.mu.Lock()
	a.state = "testing"
	a.kind = kind
	a.done = 0
	a.total = len(target)
	a.lastErr = ""
	a.taskCancel = cancel
	a.mu.Unlock()
	a.emit()

	go func() {
		results := map[string]model.TestResult{}
		for _, p := range target {
			if ctx.Err() != nil {
				break
			}
			res := nettest.RealTestProfile(ctx, p, opts)
			if ctx.Err() != nil {
				break
			}
			results[p.ID] = res
			_, _ = a.store.Update(func(d *model.StoreData) error {
				d.Results[p.ID] = res
				return nil
			})
			a.mu.Lock()
			a.done++
			a.mu.Unlock()
			a.emit()
		}

		if ctx.Err() != nil {
			a.mu.Lock()
			a.state = "idle"
			a.kind = ""
			a.taskCancel = nil
			a.mu.Unlock()
			a.emit()
			return
		}

		if autoConnect {
			best := nettest.PickBest(target, results)
			if best == nil {
				a.mu.Lock()
				a.state = "idle"
				a.kind = ""
				a.lastErr = "NO_WORKING_SERVER"
				a.taskCancel = nil
				a.mu.Unlock()
				a.emit()
				return
			}
			_, _ = a.store.Update(func(d *model.StoreData) error {
				d.Selected = best.ID
				return nil
			})
			_ = a.connectProfile(*best, opts)
			return
		}

		a.mu.Lock()
		a.state = "idle"
		a.kind = ""
		a.taskCancel = nil
		a.mu.Unlock()
		a.emit()
	}()
	return nil
}

const DesktopVersion = "1.4.2"

// RunSpeedTest runs the dedicated Cloudflare Speed Test (Direct + VPN if connected).
func (a *App) RunSpeedTest() model.SpeedReport {
	a.mu.Lock()
	vpnPort := 0
	tunActive := false
	serverName := ""
	if a.state == "connected" && a.engine != nil {
		vpnPort = a.engine.HTTPPort
		tunActive = a.activeTun
		serverName = a.activeName
	}
	a.mu.Unlock()
	ctx, cancel := context.WithTimeout(context.Background(), 45*time.Second)
	defer cancel()
	return nettest.RunCloudflareSpeedTest(ctx, vpnPort, tunActive, serverName)
}

// CheckForUpdates checks GitHub Releases for a newer version of Xenet.
func (a *App) CheckForUpdates() nettest.UpdateResult {
	a.mu.Lock()
	proxyPort := 0
	if a.state == "connected" && a.engine != nil {
		proxyPort = a.engine.HTTPPort
	}
	a.mu.Unlock()
	ctx, cancel := context.WithTimeout(context.Background(), 15*time.Second)
	defer cancel()
	return nettest.CheckForUpdates(ctx, DesktopVersion, proxyPort)
}

func (a *App) autoSubLoop() {
	check := func() {
		d := a.store.Load()
		if d.Options.SubAutoUpdateHours <= 0 || len(d.Groups) == 0 {
			return
		}
		now := time.Now().UnixMilli()
		for _, g := range d.Groups {
			if g.URL != "" && nettest.IsSubDue(g.Updated, d.Options.SubAutoUpdateHours, now) {
				_, _ = a.fetchAndSaveGroup(g.ID, g.Name, g.URL, false)
			}
		}
	}
	// Initial check shortly after launch
	select {
	case <-time.After(6 * time.Second):
		check()
	case <-a.stopAutoSub:
		return
	}
	ticker := time.NewTicker(15 * time.Minute)
	defer ticker.Stop()
	for {
		select {
		case <-ticker.C:
			check()
		case <-a.stopAutoSub:
			return
		}
	}
}
