package core

import (
	"bytes"
	"errors"
	"fmt"
	"net"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"time"

	"app.xenet.desktop/internal/model"
)

// Instance represents a running xray (and optional SSH) engine instance.
type Instance struct {
	HTTPPort  int
	SocksPort int

	cmd        *exec.Cmd
	ssh        *SSHTunnel
	configFile string
	done       chan struct{}
	stderr     bytes.Buffer
	mu         sync.Mutex
	stopped    bool
}

var (
	certCacheMu sync.Mutex
	certCache   = map[string]certEntry{}
)

type certEntry struct {
	sha256    string
	expiresAt time.Time
}

// FindXrayBinary locates the bundled xray/xray.exe binary next to the app executable or in PATH.
func FindXrayBinary() (string, string, error) {
	name := "xray"
	if runtime.GOOS == "windows" {
		name = "xray.exe"
	}
	exe, err := os.Executable()
	if err == nil {
		if resolved, rErr := filepath.EvalSymlinks(exe); rErr == nil {
			exe = resolved
		}
		exeDir := filepath.Dir(exe)
		candidates := []string{
			filepath.Join(exeDir, name),
			filepath.Join(exeDir, "bin", name),
			filepath.Join(exeDir, "..", "lib", "xenet", name),
		}
		if runtime.GOOS != "windows" {
			candidates = append(candidates, filepath.Join("/opt/xenet", name))
		}
		for _, c := range candidates {
			if st, err := os.Stat(c); err == nil && !st.IsDir() {
				return c, filepath.Dir(c), nil
			}
		}
	}
	if p, err := exec.LookPath(name); err == nil {
		if resolved, rErr := filepath.EvalSymlinks(p); rErr == nil {
			p = resolved
		}
		return p, filepath.Dir(p), nil
	}
	return "", "", errors.New("XRAY_NOT_FOUND")
}

// FreePort allocates an available localhost TCP port.
func FreePort() (int, error) {
	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return 0, err
	}
	port := ln.Addr().(*net.TCPAddr).Port
	_ = ln.Close()
	return port, nil
}

func resolveCertPin(p model.Profile, timeout time.Duration) string {
	needs, host, port, sni := NeedsCertPin(p)
	if !needs {
		return ""
	}
	key := fmt.Sprintf("%s:%d:%s", host, port, sni)
	certCacheMu.Lock()
	if e, ok := certCache[key]; ok && time.Now().Before(e.expiresAt) {
		certCacheMu.Unlock()
		return e.sha256
	}
	certCacheMu.Unlock()

	sha := FetchTLSCertSHA256(host, port, sni, timeout)
	if sha != "" {
		certCacheMu.Lock()
		certCache[key] = certEntry{sha256: sha, expiresAt: time.Now().Add(15 * time.Minute)}
		certCacheMu.Unlock()
	}
	return sha
}

// Start launches an Xray (and optional SSH) instance for the given profile.
func Start(p model.Profile, opts model.ConnectionOptions, enableTUN bool, dualSSH bool) (*Instance, error) {
	if enableTUN && (opts.MTUMode == "auto" || (opts.MTUMode == "" && opts.MTU == 1400)) {
		opts.MTU = adaptiveMTU(serverMTU(p.Host, opts.DNS), p.Protocol == "ssh")
	}
	xrayBin, assetDir, err := FindXrayBinary()
	if err != nil {
		return nil, err
	}
	httpPort, err := FreePort()
	if err != nil {
		return nil, err
	}
	socksPort, err := FreePort()
	if err != nil || socksPort == httpPort {
		socksPort, err = FreePort()
		if err != nil {
			return nil, err
		}
	}

	hasGeosite := false
	if _, err := os.Stat(filepath.Join(assetDir, "geosite.dat")); err == nil {
		hasGeosite = true
	}

	var sshTun *SSHTunnel
	var cfgJSON string
	params := BuildParams{
		HTTPPort:   httpPort,
		SocksPort:  socksPort,
		Options:    opts,
		EnableTUN:  enableTUN,
		HasGeosite: hasGeosite,
	}

	if p.Protocol == "ssh" {
		sshTun, err = StartSSHTunnel(p, 10*time.Second, dualSSH)
		if err != nil {
			return nil, err
		}
		cfgJSON, err = BuildForLocalSocks(sshTun.LocalPort, params)
	} else {
		params.CertSHA256 = resolveCertPin(p, 4*time.Second)
		cfgJSON, err = Build(p, params)
	}
	if err != nil {
		if sshTun != nil {
			sshTun.Close()
		}
		return nil, err
	}

	tmp, err := os.CreateTemp("", "xenet-xray-*.json")
	if err != nil {
		if sshTun != nil {
			sshTun.Close()
		}
		return nil, err
	}
	if _, err := tmp.WriteString(cfgJSON); err != nil {
		_ = tmp.Close()
		_ = os.Remove(tmp.Name())
		if sshTun != nil {
			sshTun.Close()
		}
		return nil, err
	}
	_ = tmp.Close()

	if runtime.GOOS != "windows" {
		if st, stErr := os.Stat(xrayBin); stErr == nil && st.Mode()&0o111 == 0 {
			_ = os.Chmod(xrayBin, 0o755)
		}
	}

	cmd := exec.Command(xrayBin, "run", "-c", tmp.Name())
	cmd.Dir = assetDir
	cmd.Env = append(os.Environ(), "XRAY_LOCATION_ASSET="+assetDir)
	hideWindow(cmd)

	inst := &Instance{
		HTTPPort:   httpPort,
		SocksPort:  socksPort,
		cmd:        cmd,
		ssh:        sshTun,
		configFile: tmp.Name(),
		done:       make(chan struct{}),
	}
	cmd.Stderr = &inst.stderr

	if err := cmd.Start(); err != nil {
		_ = os.Remove(tmp.Name())
		if sshTun != nil {
			sshTun.Close()
		}
		return nil, err
	}

	go func() {
		_ = cmd.Wait()
		close(inst.done)
	}()

	// Wait for local HTTP inbound to start listening (longer window for first-time Wintun/TUN creation).
	waitDur := 4 * time.Second
	if enableTUN {
		waitDur = 8 * time.Second
	}
	deadline := time.Now().Add(waitDur)
	for time.Now().Before(deadline) {
		select {
		case <-inst.done:
			inst.Stop()
			msg := strings.TrimSpace(inst.stderr.String())
			if strings.Contains(strings.ToLower(msg), "permission") || strings.Contains(strings.ToLower(msg), "operation not permitted") || strings.Contains(strings.ToLower(msg), "access is denied") {
				return nil, errors.New("TUN_PERMISSION_REQUIRED")
			}
			return nil, errors.New("CORE_START")
		default:
		}
		if c, err := net.DialTimeout("tcp", fmt.Sprintf("127.0.0.1:%d", httpPort), 120*time.Millisecond); err == nil {
			_ = c.Close()
			return inst, nil
		}
		time.Sleep(80 * time.Millisecond)
	}
	inst.Stop()
	return nil, errors.New("CORE_START")
}

// Alive requires both Xray and, for SSH profiles, a connected transport.
func (i *Instance) Alive() bool {
	if i == nil || (i.ssh != nil && !i.ssh.connected()) {
		return false
	}
	select {
	case <-i.done:
		return false
	default:
		return true
	}
}

// Stop terminates the Xray process and any chained SSH tunnel cleanly.
func (i *Instance) Stop() {
	if i == nil {
		return
	}
	i.mu.Lock()
	if i.stopped {
		i.mu.Unlock()
		return
	}
	i.stopped = true
	i.mu.Unlock()

	if i.cmd != nil && i.cmd.Process != nil {
		_ = i.cmd.Process.Signal(os.Interrupt)
		select {
		case <-i.done:
		case <-time.After(800 * time.Millisecond):
			_ = i.cmd.Process.Kill()
			select {
			case <-i.done:
			case <-time.After(500 * time.Millisecond):
			}
		}
	}
	if i.ssh != nil {
		i.ssh.Close()
	}
	if i.configFile != "" {
		_ = os.Remove(i.configFile)
	}
}
