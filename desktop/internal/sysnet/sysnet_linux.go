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

// SetSystemProxy configures GNOME/KDE desktop proxy settings on Linux.
func SetSystemProxy(httpPort, socksPort int) error {
	if _, err := exec.LookPath("gsettings"); err == nil {
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy", "mode", "manual").Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.http", "host", "127.0.0.1").Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.http", "port", fmt.Sprintf("%d", httpPort)).Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.https", "host", "127.0.0.1").Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.https", "port", fmt.Sprintf("%d", httpPort)).Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.socks", "host", "127.0.0.1").Run()
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy.socks", "port", fmt.Sprintf("%d", socksPort)).Run()
	}
	for _, kw := range []string{"kwriteconfig6", "kwriteconfig5"} {
		if _, err := exec.LookPath(kw); err == nil {
			_ = exec.Command(kw, "--file", "kioslaverc", "--group", "Proxy Settings", "--key", "ProxyType", "1").Run()
			_ = exec.Command(kw, "--file", "kioslaverc", "--group", "Proxy Settings", "--key", "httpProxy", fmt.Sprintf("http://127.0.0.1:%d", httpPort)).Run()
			_ = exec.Command(kw, "--file", "kioslaverc", "--group", "Proxy Settings", "--key", "httpsProxy", fmt.Sprintf("http://127.0.0.1:%d", httpPort)).Run()
			_ = exec.Command(kw, "--file", "kioslaverc", "--group", "Proxy Settings", "--key", "socksProxy", fmt.Sprintf("socks://127.0.0.1:%d", socksPort)).Run()
			break
		}
	}
	return nil
}

// ClearSystemProxy disables GNOME/KDE desktop proxy settings on Linux.
func ClearSystemProxy() error {
	if _, err := exec.LookPath("gsettings"); err == nil {
		_ = exec.Command("gsettings", "set", "org.gnome.system.proxy", "mode", "none").Run()
	}
	for _, kw := range []string{"kwriteconfig6", "kwriteconfig5"} {
		if _, err := exec.LookPath(kw); err == nil {
			_ = exec.Command(kw, "--file", "kioslaverc", "--group", "Proxy Settings", "--key", "ProxyType", "0").Run()
			break
		}
	}
	return nil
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
