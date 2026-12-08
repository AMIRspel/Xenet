package tray

import (
	"fmt"
	"sync"

	"fyne.io/systray"
)

// Actions defines callbacks invoked from the OS System Tray menu.
type Actions struct {
	OnToggleConnect func()
	OnToggleMode    func()
	OnShowWindow    func()
	OnQuit          func()
}

// Controller manages the native Windows/Linux system tray icon and live status menu.
type Controller struct {
	mu      sync.Mutex
	ready   bool
	stopped bool

	mStatus *systray.MenuItem
	mToggle *systray.MenuItem
	mMode   *systray.MenuItem
	mShow   *systray.MenuItem
	mQuit   *systray.MenuItem
}

// Start launches the system tray icon in a background goroutine (non-blocking for Wails).
func Start(actions Actions) *Controller {
	c := &Controller{}
	go systray.Run(func() {
		systray.SetIcon(iconBytes)
		systray.SetTitle("Xenet")
		systray.SetTooltip("Xenet VPN")

		mStatus := systray.AddMenuItem("Xenet · Disconnected", "Current VPN status")
		mStatus.Disable()
		mToggle := systray.AddMenuItem("Connect", "Connect or disconnect VPN")
		mMode := systray.AddMenuItem("Mode: System Proxy", "Switch between System Proxy and TUN Mode")
		systray.AddSeparator()
		mShow := systray.AddMenuItem("Show Xenet", "Open Xenet window")
		mQuit := systray.AddMenuItem("Quit Xenet", "Disconnect and quit")

		c.mu.Lock()
		c.mStatus = mStatus
		c.mToggle = mToggle
		c.mMode = mMode
		c.mShow = mShow
		c.mQuit = mQuit
		c.ready = true
		c.mu.Unlock()

		go func() {
			for {
				select {
				case <-mToggle.ClickedCh:
					if actions.OnToggleConnect != nil {
						go actions.OnToggleConnect()
					}
				case <-mMode.ClickedCh:
					if actions.OnToggleMode != nil {
						go actions.OnToggleMode()
					}
				case <-mShow.ClickedCh:
					if actions.OnShowWindow != nil {
						go actions.OnShowWindow()
					}
				case <-mQuit.ClickedCh:
					if actions.OnQuit != nil {
						go actions.OnQuit()
					}
					return
				}
			}
		}()
	}, func() {})
	return c
}

// Update refreshes the tray tooltip and menu items to reflect live VPN state.
func (c *Controller) Update(state, activeName, mode string) {
	if c == nil {
		return
	}
	c.mu.Lock()
	defer c.mu.Unlock()
	if !c.ready || c.stopped {
		return
	}

	modeLabel := "System Proxy"
	if mode == "tun" {
		modeLabel = "TUN Mode"
	}
	c.mMode.SetTitle("Mode: " + modeLabel)

	switch state {
	case "connected":
		title := "Xenet · Connected"
		if activeName != "" {
			title = fmt.Sprintf("Connected · %s", activeName)
		}
		c.mStatus.SetTitle(title)
		c.mToggle.SetTitle("Disconnect")
		systray.SetTooltip(title + " (" + modeLabel + ")")
	case "starting":
		c.mStatus.SetTitle("Xenet · Connecting…")
		c.mToggle.SetTitle("Cancel")
		systray.SetTooltip("Xenet · Connecting…")
	case "testing":
		c.mStatus.SetTitle("Xenet · Testing servers…")
		c.mToggle.SetTitle("Stop Test")
		systray.SetTooltip("Xenet · Testing…")
	default:
		c.mStatus.SetTitle("Xenet · Disconnected")
		c.mToggle.SetTitle("Connect")
		systray.SetTooltip("Xenet · Disconnected (" + modeLabel + ")")
	}
}

// Stop removes the system tray icon cleanly on application exit.
func (c *Controller) Stop() {
	if c == nil {
		return
	}
	c.mu.Lock()
	if c.stopped {
		c.mu.Unlock()
		return
	}
	c.stopped = true
	c.mu.Unlock()
	systray.Quit()
}
