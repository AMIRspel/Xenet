//go:build windows

package sysnet

import (
	"fmt"
	"os"
	"path/filepath"
	"strconv"
	"syscall"
	"unsafe"

	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

var (
	wininet               = syscall.NewLazyDLL("wininet.dll")
	procInternetSetOption = wininet.NewProc("InternetSetOptionW")
	shell32               = syscall.NewLazyDLL("shell32.dll")
	procShellExecuteW     = shell32.NewProc("ShellExecuteW")
)

const (
	internetOptionSettingsChanged = 39
	internetOptionRefresh         = 37
	internetRegKey                = `Software\Microsoft\Windows\CurrentVersion\Internet Settings`
)

func refreshWinInet() {
	_, _, _ = procInternetSetOption.Call(0, internetOptionSettingsChanged, 0, 0)
	_, _, _ = procInternetSetOption.Call(0, internetOptionRefresh, 0, 0)
}

func SetSystemProxy(httpPort, socksPort int) (func() error, error) {
	field := func(name, value string) setting {
		return setting{value, func() (string, error) {
			k, err := registry.OpenKey(registry.CURRENT_USER, internetRegKey, registry.QUERY_VALUE)
			if err != nil {
				return "", err
			}
			defer k.Close()
			var v string
			if name == "ProxyEnable" {
				var n uint64
				n, _, err = k.GetIntegerValue(name)
				v = fmt.Sprint(n)
			} else {
				v, _, err = k.GetStringValue(name)
			}
			if err == registry.ErrNotExist {
				return "\x00", nil
			}
			return v, err
		}, func(v string) error {
			k, err := registry.OpenKey(registry.CURRENT_USER, internetRegKey, registry.SET_VALUE)
			if err != nil {
				return err
			}
			defer k.Close()
			if v == "\x00" {
				return k.DeleteValue(name)
			}
			if name == "ProxyEnable" {
				n, err := strconv.ParseUint(v, 10, 32)
				if err != nil {
					return err
				}
				return k.SetDWordValue(name, uint32(n))
			}
			return k.SetStringValue(name, v)
		}}
	}
	restore, err := applyProxy([]setting{
		field("ProxyServer", fmt.Sprintf("127.0.0.1:%d", httpPort)),
		field("ProxyOverride", "localhost;127.*;10.*;172.16.*;192.168.*;<local>"),
		field("ProxyEnable", "1"),
	})
	refreshWinInet()
	if err != nil {
		return nil, err
	}
	return func() error { defer refreshWinInet(); return restore() }, nil
}

func isAdmin() bool {
	var sid *windows.SID
	err := windows.AllocateAndInitializeSid(
		&windows.SECURITY_NT_AUTHORITY,
		2,
		windows.SECURITY_BUILTIN_DOMAIN_RID,
		windows.DOMAIN_ALIAS_RID_ADMINS,
		0, 0, 0, 0, 0, 0,
		&sid,
	)
	if err != nil {
		return false
	}
	defer windows.FreeSid(sid)
	token := windows.Token(0)
	member, err := token.IsMember(sid)
	return err == nil && member
}

// GetTunStatus reports whether Windows has Administrator rights for TUN mode.
func GetTunStatus() model.TunStatus {
	admin := isAdmin()
	_, assetDir, err := core.FindXrayBinary()
	hasWintun := false
	if err == nil {
		if _, stErr := os.Stat(filepath.Join(assetDir, "wintun.dll")); stErr == nil {
			hasWintun = true
		}
	}
	if admin && hasWintun {
		return model.TunStatus{
			Ready:      true,
			Platform:   "windows",
			Detail:     "Administrator privileges active — TUN Mode ready.",
			CanRequest: false,
		}
	}
	if admin && !hasWintun {
		return model.TunStatus{
			Ready:      false,
			Platform:   "windows",
			Detail:     "wintun.dll not found next to xray.exe — System Proxy is available.",
			CanRequest: false,
		}
	}
	return model.TunStatus{
		Ready:      false,
		Platform:   "windows",
		Detail:     "TUN Mode requires Administrator privileges (Windows UAC) to create the virtual VPN adapter.",
		CanRequest: true,
	}
}

// RequestTunPermission prompts Windows UAC to relaunch Xenet with Administrator privileges.
func RequestTunPermission() RequestResult {
	if isAdmin() {
		return RequestResult{Granted: true, Message: "TUN permissions already granted.", UpdatedStatus: GetTunStatus()}
	}
	exe, err := os.Executable()
	if err != nil {
		return RequestResult{Granted: false, Message: "Could not locate executable.", UpdatedStatus: GetTunStatus()}
	}
	verb, _ := syscall.UTF16PtrFromString("runas")
	file, _ := syscall.UTF16PtrFromString(exe)
	cwd, _ := syscall.UTF16PtrFromString(filepath.Dir(exe))
	ret, _, _ := procShellExecuteW.Call(
		0,
		uintptr(unsafe.Pointer(verb)),
		uintptr(unsafe.Pointer(file)),
		0,
		uintptr(unsafe.Pointer(cwd)),
		1, // SW_SHOWNORMAL
	)
	if ret <= 32 {
		return RequestResult{Granted: false, Message: "Administrator permission was cancelled. System Proxy mode remains available.", UpdatedStatus: GetTunStatus()}
	}
	return RequestResult{Granted: true, Relaunching: true, Message: "Relaunching Xenet with Administrator privileges…", UpdatedStatus: GetTunStatus()}
}
