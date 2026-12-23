//go:build !windows

package sysnet

import (
	"fmt"
	"os"
	"os/exec"
	"strings"

	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
)

func SetSystemProxy(httpPort, socksPort int) (func() error, error) {
	var settings []setting
	if strings.Contains(strings.ToLower(os.Getenv("XDG_CURRENT_DESKTOP")), "kde") || os.Getenv("KDE_FULL_SESSION") == "true" {
		suffix := "6"
		if _, err := exec.LookPath("kwriteconfig6"); err != nil {
			suffix = "5"
		}
		add := func(key, value string) {
			args := []string{"--file", "kioslaverc", "--group", "Proxy Settings", "--key", key}
			settings = append(settings, setting{value, func() (string, error) {
				out, err := exec.Command("kreadconfig"+suffix, append(args, "--default", "__XENET_MISSING__")...).Output()
				return strings.TrimSuffix(string(out), "\n"), err
			}, func(v string) error {
				if v == "__XENET_MISSING__" {
					v = "--delete"
				}
				return exec.Command("kwriteconfig"+suffix, append(args, v)...).Run()
			}})
		}
		add("httpProxy", fmt.Sprintf("http://127.0.0.1:%d", httpPort))
		add("httpsProxy", fmt.Sprintf("http://127.0.0.1:%d", httpPort))
		add("socksProxy", fmt.Sprintf("socks://127.0.0.1:%d", socksPort))
		add("ProxyType", "1")
	} else {
		add := func(schema, key, value string) {
			settings = append(settings, setting{value, func() (string, error) {
				out, err := exec.Command("gsettings", "get", schema, key).Output()
				return strings.TrimSpace(string(out)), err
			}, func(v string) error { return exec.Command("gsettings", "set", schema, key, v).Run() }})
		}
		for _, kind := range []string{"http", "https", "socks"} {
			port := httpPort
			if kind == "socks" {
				port = socksPort
			}
			schema := "org.gnome.system.proxy." + kind
			add(schema, "host", "'127.0.0.1'")
			add(schema, "port", fmt.Sprint(port))
		}
		add("org.gnome.system.proxy", "mode", "'manual'")
	}
	return applyProxy(settings)
}

func hasLinuxTunCap() bool {
	if os.Geteuid() == 0 {
		return true
	}
	xrayBin, _, err := core.FindXrayBinary()
	if err != nil {
		return false
	}
	for _, getcap := range []string{"getcap", "/sbin/getcap", "/usr/sbin/getcap"} {
		if out, err := exec.Command(getcap, xrayBin).CombinedOutput(); err == nil {
			s := strings.ToLower(string(out))
			if strings.Contains(s, "cap_net_admin") {
				return true
			}
		}
	}
	return false
}

// GetTunStatus reports whether Xray has CAP_NET_ADMIN (or root) for TUN mode on Linux.
func GetTunStatus() model.TunStatus {
	if hasLinuxTunCap() {
		return model.TunStatus{
			Ready:      true,
			Platform:   "linux",
			Detail:     "CAP_NET_ADMIN granted — TUN Mode ready without running GUI as root.",
			CanRequest: false,
		}
	}
	_, hasPkexec := exec.LookPath("pkexec")
	detail := "TUN Mode needs one-time CAP_NET_ADMIN permission on the bundled Xray engine to create tun0."
	if hasPkexec != nil {
		if xrayBin, _, err := core.FindXrayBinary(); err == nil {
			detail = fmt.Sprintf("Run once in terminal: sudo setcap cap_net_admin,cap_net_bind_service=+eip %q", xrayBin)
		}
	}
	return model.TunStatus{
		Ready:      false,
		Platform:   "linux",
		Detail:     detail,
		CanRequest: hasPkexec == nil,
	}
}

// RequestTunPermission uses Polkit (pkexec) to grant CAP_NET_ADMIN to the bundled xray binary once.
func RequestTunPermission() RequestResult {
	if hasLinuxTunCap() {
		return RequestResult{Granted: true, Message: "TUN permissions already granted.", UpdatedStatus: GetTunStatus()}
	}
	xrayBin, _, err := core.FindXrayBinary()
	if err != nil {
		return RequestResult{Granted: false, Message: "Bundled xray binary not found.", UpdatedStatus: GetTunStatus()}
	}
	setcap := "setcap"
	for _, p := range []string{"/usr/sbin/setcap", "/sbin/setcap"} {
		if _, stErr := os.Stat(p); stErr == nil {
			setcap = p
			break
		}
	}
	cmd := exec.Command("pkexec", setcap, "cap_net_admin,cap_net_bind_service=+eip", xrayBin)
	if out, err := cmd.CombinedOutput(); err != nil {
		msg := strings.TrimSpace(string(out))
		if msg == "" {
			msg = "Permission prompt was cancelled. System Proxy mode remains available."
		}
		return RequestResult{Granted: false, Message: msg, UpdatedStatus: GetTunStatus()}
	}
	status := GetTunStatus()
	return RequestResult{
		Granted:       status.Ready,
		Message:       "TUN Mode permission granted! You can now use full-device VPN.",
		UpdatedStatus: status,
	}
}
