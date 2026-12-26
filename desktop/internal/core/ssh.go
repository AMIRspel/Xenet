package core

import (
	"bytes"
	"context"
	"crypto/tls"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/store"
	"golang.org/x/crypto/ssh"
)

// SSHTunnel runs a high-speed dual-session SSH pool exposing a local SOCKS5 proxy.
type SSHTunnel struct {
	LocalPort int

	ln            net.Listener
	mu            sync.Mutex
	clients       []*ssh.Client
	rr            uint64
	loads         map[*ssh.Client]*atomic.Int32
	closed        atomic.Bool
	gatewayPort   int
	priorityUntil atomic.Int64
	retryLast     *ssh.Client
	retryAfter    time.Time
}

// StartSSHTunnel connects to the SSH server (with optional 2nd parallel session) and starts a local SOCKS5 listener.
func StartSSHTunnel(p model.Profile, timeout time.Duration, dual bool) (*SSHTunnel, error) {
	if timeout <= 0 {
		timeout = 10 * time.Second
	}
	var outs []map[string]any
	if err := json.Unmarshal([]byte(p.Outbounds), &outs); err != nil || len(outs) == 0 {
		return nil, errors.New("BAD_SSH_CONFIG")
	}
	set, _ := outs[0]["settings"].(map[string]any)
	if set == nil {
		return nil, errors.New("BAD_SSH_CONFIG")
	}
	host, _ := set["address"].(string)
	if host == "" {
		host = p.Host
	}
	port := p.Port
	if pf, ok := set["port"].(float64); ok && pf > 0 {
		port = int(pf)
	}
	if port <= 0 {
		port = 22
	}
	user, _ := set["user"].(string)
	pass, _ := set["password"].(string)
	privKey, _ := set["privateKey"].(string)
	passphrase, _ := set["passphrase"].(string)
	sni, _ := set["sni"].(string)

	var auths []ssh.AuthMethod
	if privKey != "" {
		var signer ssh.Signer
		var err error
		if passphrase != "" {
			signer, err = ssh.ParsePrivateKeyWithPassphrase([]byte(privKey), []byte(passphrase))
		} else {
			signer, err = ssh.ParsePrivateKey([]byte(privKey))
		}
		if err == nil {
			auths = append(auths, ssh.PublicKeys(signer))
		}
	}
	if pass != "" {
		auths = append(auths, ssh.Password(pass))
		auths = append(auths, ssh.KeyboardInteractive(func(u, instruction string, questions []string, echos []bool) ([]string, error) {
			ans := make([]string, len(questions))
			for i := range ans {
				ans[i] = pass
			}
			return ans, nil
		}))
	}
	if user == "" || len(auths) == 0 {
		return nil, errors.New("BAD_SSH_AUTH")
	}

	dir, err := os.UserConfigDir()
	if err != nil {
		return nil, errHostKeyStore
	}
	endpoint := net.JoinHostPort(strings.ToLower(host), fmt.Sprint(port)) + "|" + strings.ToLower(sni)
	cfg := &ssh.ClientConfig{
		User: user,
		Auth: auths,
		HostKeyCallback: func(_ string, _ net.Addr, key ssh.PublicKey) error {
			return checkServerKey(filepath.Join(dir, store.ConfigName, "ssh-hosts"), endpoint, ssh.FingerprintSHA256(key))
		},
		Timeout: timeout,
		Config: ssh.Config{
			Ciphers: []string{"chacha20-poly1305@openssh.com", "aes128-gcm@openssh.com", "aes256-gcm@openssh.com", "aes128-ctr", "aes256-ctr"},
		},
	}

	addr := net.JoinHostPort(host, fmt.Sprintf("%d", port))
	dialOne := func() (*ssh.Client, error) {
		var rawConn net.Conn
		var err error
		d := &net.Dialer{Timeout: timeout, KeepAlive: 15 * time.Second}
		if sni != "" {
			rawConn, err = tls.DialWithDialer(d, "tcp", addr, &tls.Config{
				ServerName: sni,
				MinVersion: tls.VersionTLS12,
			})
		} else {
			rawConn, err = d.Dial("tcp", addr)
		}
		if err != nil {
			return nil, errors.New("SSH_CONNECT")
		}
		if tc, ok := rawConn.(*net.TCPConn); ok {
			_ = tc.SetNoDelay(true)
			_ = tc.SetReadBuffer(512 * 1024)
			_ = tc.SetWriteBuffer(512 * 1024)
		}
		if err := rawConn.SetDeadline(time.Now().Add(timeout)); err != nil {
			rawConn.Close()
			return nil, errors.New("SSH_CONNECT")
		}
		c, chans, reqs, err := ssh.NewClientConn(rawConn, addr, cfg)
		if err != nil {
			_ = rawConn.Close()
			if errors.Is(err, errHostKeyChanged) {
				return nil, errHostKeyChanged
			}
			if errors.Is(err, errHostKeyStore) {
				return nil, errHostKeyStore
			}
			return nil, errors.New("SSH_AUTH_FAILED")
		}
		if err := rawConn.SetDeadline(time.Time{}); err != nil {
			c.Close()
			return nil, errors.New("SSH_CONNECT")
		}
		return ssh.NewClient(c, chans, reqs), nil
	}

	primary, err := dialOne()
	if err != nil {
		return nil, err
	}

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		_ = primary.Close()
		return nil, err
	}

	gateway, _ := set["udpgwPort"].(float64)
	if gateway < 1 || gateway > 65535 || gateway != float64(int(gateway)) {
		gateway = 0
	}
	t := &SSHTunnel{
		LocalPort:   ln.Addr().(*net.TCPAddr).Port,
		ln:          ln,
		clients:     []*ssh.Client{primary},
		gatewayPort: int(gateway),
	}

	go t.watchClient(primary)
	// A second transport lets new channels survive loss of one session.
	if dual {
		go func() {
			if t.closed.Load() {
				return
			}
			if c2, err := dialOne(); err == nil {
				t.mu.Lock()
				if t.closed.Load() {
					_ = c2.Close()
				} else {
					t.clients = append(t.clients, c2)
					go t.watchClient(c2)
				}
				t.mu.Unlock()
			}
		}()
	}

	go t.keepAliveLoop()
	go t.acceptLoop()
	return t, nil
}

// Remove dead transports immediately instead of sending every other request to a stale session.
func (t *SSHTunnel) watchClient(c *ssh.Client) {
	_ = c.Wait()
	t.mu.Lock()
	defer t.mu.Unlock()
	for i, client := range t.clients {
		if client == c {
			t.clients = append(t.clients[:i], t.clients[i+1:]...)
			return
		}
	}
}

func (t *SSHTunnel) connected() bool {
	t.mu.Lock()
	defer t.mu.Unlock()
	return !t.closed.Load() && len(t.clients) > 0
}

func (t *SSHTunnel) keepAliveLoop() {
	ticker := time.NewTicker(20 * time.Second)
	defer ticker.Stop()
	for range ticker.C {
		if !t.connected() {
			return
		}
		t.mu.Lock()
		list := append([]*ssh.Client(nil), t.clients...)
		t.mu.Unlock()
		for _, c := range list {
			go func(client *ssh.Client) {
				// A negative SSH response still confirms reachability. Only a transport
				// error or a missing reply retires the session.
				timer := time.AfterFunc(15*time.Second, func() { client.Close() })
				_, _, err := client.SendRequest("keepalive@openssh.com", true, nil)
				timer.Stop()
				if err != nil {
					client.Close()
				}
			}(c)
		}
	}
}

func (t *SSHTunnel) acceptLoop() {
	for {
		conn, err := t.ln.Accept()
		if err != nil {
			return
		}
		go t.handleSocks5(conn)
	}
}

func (t *SSHTunnel) reserve(exclude *ssh.Client) (*ssh.Client, *atomic.Int32) {
	t.mu.Lock()
	defer t.mu.Unlock()
	if t.loads == nil {
		t.loads = make(map[*ssh.Client]*atomic.Int32)
	}
	var client *ssh.Client
	var load *atomic.Int32
	t.rr++
	for i := range t.clients {
		c := t.clients[(int(t.rr%uint64(len(t.clients)))+i)%len(t.clients)]
		if c == exclude || (exclude == nil && len(t.clients) > 1 && c == t.retryLast && time.Now().Before(t.retryAfter)) {
			continue
		}
		if t.loads[c] == nil {
			t.loads[c] = new(atomic.Int32)
		}
		if load == nil || t.loads[c].Load() < load.Load() {
			client, load = c, t.loads[c]
		}
	}
	if load != nil {
		load.Add(1)
	}
	return client, load
}

var relayBuffers = sync.Pool{New: func() any { b := make([]byte, 64*1024); return &b }}

// A short lease gives new requests a chance to drain without a permanent rate limit.
var relayEpoch = time.Now()

func (t *SSHTunnel) prioritize() {
	t.priorityUntil.Store(int64(time.Since(relayEpoch) + 250*time.Millisecond))
}

type flowWindow struct {
	start time.Duration
	bytes int
	large bool
}

func (w *flowWindow) update(now time.Duration, n, load int, interactive bool) bool {
	w.bytes += n
	elapsed := now - w.start
	if interactive || load > 16 || elapsed > time.Second {
		w.large = false
	} else if elapsed >= 200*time.Millisecond || w.bytes >= 262144 {
		rate := int64(w.bytes) * int64(time.Second) / max(int64(elapsed), 1)
		if rate >= 1048576 {
			w.large = true
		} else if rate < 262144 {
			w.large = false
		}
	} else {
		return w.large
	}
	w.start = now
	w.bytes = 0
	return w.large
}

func (t *SSHTunnel) relay(dst io.Writer, src io.Reader, load *atomic.Int32) error {
	small := make([]byte, 8192)
	var large *[]byte
	bulk := false
	defer func() {
		if bulk {
			load.Add(-4)
		}
		if large != nil {
			relayBuffers.Put(large)
		}
	}()
	window := flowWindow{start: time.Since(relayEpoch)}
	total, burst := 0, 0
	for {
		buf := small
		if large != nil {
			buf = *large
		}
		n, err := src.Read(buf)
		if n > 0 {
			written, e := dst.Write(buf[:n])
			if e != nil {
				return e
			}
			if written != n {
				return io.ErrShortWrite
			}
			if !bulk {
				total += n
				if total >= 262144 {
					bulk = true
					load.Add(4)
				}
			}
			if bulk {
				now := time.Since(relayEpoch)
				priority := int64(now) < t.priorityUntil.Load()
				if window.update(now, n, int(load.Load()), priority) {
					if large == nil {
						large = relayBuffers.Get().(*[]byte)
					}
				} else if large != nil {
					relayBuffers.Put(large)
					large = nil
				}
				if priority {
					burst += n
					if burst >= 131072 {
						time.Sleep(time.Millisecond)
						burst = 0
					}
				} else {
					burst = 0
				}
			}
		}
		if err == io.EOF {
			return nil
		}
		if err != nil {
			return err
		}
	}
}

func (t *SSHTunnel) handleSocks5(conn net.Conn) {
	defer conn.Close()
	if tc, ok := conn.(*net.TCPConn); ok {
		_ = tc.SetNoDelay(true)
	}
	_ = conn.SetDeadline(time.Now().Add(15 * time.Second))

	hdr := make([]byte, 2)
	if _, err := io.ReadFull(conn, hdr); err != nil || hdr[0] != 5 {
		return
	}
	methods := make([]byte, hdr[1])
	if _, err := io.ReadFull(conn, methods); err != nil {
		return
	}
	if bytes.IndexByte(methods, 0) < 0 {
		_, _ = conn.Write([]byte{5, 255})
		return
	}
	if _, err := conn.Write([]byte{5, 0}); err != nil {
		return
	}

	req := make([]byte, 4)
	if _, err := io.ReadFull(conn, req); err != nil || req[0] != 5 || (req[1] != 1 && (req[1] != 3 || t.gatewayPort == 0)) {
		_, _ = conn.Write([]byte{5, 7, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}

	var host string
	switch req[3] {
	case 1:
		ip := make([]byte, 4)
		if _, err := io.ReadFull(conn, ip); err != nil {
			return
		}
		host = net.IP(ip).String()
	case 3:
		lb := make([]byte, 1)
		if _, err := io.ReadFull(conn, lb); err != nil {
			return
		}
		dom := make([]byte, lb[0])
		if _, err := io.ReadFull(conn, dom); err != nil {
			return
		}
		host = string(dom)
	case 4:
		ip := make([]byte, 16)
		if _, err := io.ReadFull(conn, ip); err != nil {
			return
		}
		host = net.IP(ip).String()
	default:
		_, _ = conn.Write([]byte{5, 8, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	pb := make([]byte, 2)
	if _, err := io.ReadFull(conn, pb); err != nil {
		return
	}
	port := binary.BigEndian.Uint16(pb)
	target := net.JoinHostPort(host, fmt.Sprintf("%d", port))
	if req[1] == 3 {
		target = fmt.Sprintf("127.0.0.1:%d", t.gatewayPort)
	}

	t.prioritize()
	client, load := t.reserve(nil)
	if client == nil {
		_, _ = conn.Write([]byte{5, 1, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	// One deadline covers both sessions. Never replay payload after a channel is accepted.
	ctx, cancel := context.WithTimeout(context.Background(), 13*time.Second)
	defer cancel()
	first, release := context.WithTimeout(ctx, 8*time.Second)
	remote, err := client.DialContext(first, "tcp", target)
	release()
	if err != nil {
		load.Add(-1)
		alternate, other := t.reserve(client)
		load = other
		if alternate != nil {
			remote, err = alternate.DialContext(ctx, "tcp", target)
			if err == nil {
				// Only penalize a session if the same target worked on the other one.
				t.mu.Lock()
				t.retryLast, t.retryAfter = client, time.Now().Add(20*time.Second)
				t.mu.Unlock()
			}
		}
	}
	if err != nil {
		if load != nil {
			load.Add(-1)
		}
		_, _ = conn.Write([]byte{5, 4, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	cancel()
	defer load.Add(-1)
	if req[1] == 3 {
		serveGateway(conn, remote, t.prioritize)
		return
	}
	defer remote.Close()
	_ = conn.SetDeadline(time.Time{})

	if _, err := conn.Write([]byte{5, 0, 0, 1, 0, 0, 0, 0, 0, 0}); err != nil {
		return
	}

	var wg sync.WaitGroup
	wg.Add(2)
	copyBuf := func(dst io.Writer, src io.Reader) {
		defer wg.Done()
		if err := t.relay(dst, src, load); err != nil {
			// A reset must wake the opposite copy. Normal EOF still permits a reply.
			_ = conn.Close()
			_ = remote.Close()
			return
		}
		if half, ok := dst.(interface{ CloseWrite() error }); ok {
			_ = half.CloseWrite()
		}
	}
	go copyBuf(remote, conn)
	go copyBuf(conn, remote)
	wg.Wait()
}

// Close shuts down the local SOCKS5 listener and all SSH sessions.
func (t *SSHTunnel) Close() {
	if !t.closed.CompareAndSwap(false, true) {
		return
	}
	if t.ln != nil {
		_ = t.ln.Close()
	}
	t.mu.Lock()
	list := t.clients
	t.clients = nil
	t.mu.Unlock()
	for _, c := range list {
		_ = c.Close()
	}
}
