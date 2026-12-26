package core

import (
	"app.xenet.desktop/internal/parser"
	"bytes"
	"crypto/ed25519"
	"crypto/rand"
	"fmt"
	"golang.org/x/crypto/ssh"
	"io"
	"net"
	"testing"
	"time"
)

func TestSSHReplyAfterHalfClose(t *testing.T) {
	dir := t.TempDir()
	for _, key := range []string{"HOME", "XDG_CONFIG_HOME", "APPDATA"} {
		t.Setenv(key, dir)
	}
	_, priv, err := ed25519.GenerateKey(rand.Reader)
	if err != nil {
		t.Fatal(err)
	}
	key, err := ssh.NewSignerFromKey(priv)
	if err != nil {
		t.Fatal(err)
	}
	cfg := &ssh.ServerConfig{NoClientAuth: true}
	cfg.AddHostKey(key)
	ln, err := net.Listen("tcp4", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	defer ln.Close()
	go func() {
		c, e := ln.Accept()
		if e != nil {
			return
		}
		defer c.Close()
		s, channels, reqs, e := ssh.NewServerConn(c, cfg)
		if e != nil {
			return
		}
		defer s.Close()
		go ssh.DiscardRequests(reqs)
		for ch := range channels {
			conn, r, e := ch.Accept()
			if e != nil {
				return
			}
			go ssh.DiscardRequests(r)
			data, _ := io.ReadAll(conn)
			conn.Write(data)
			conn.CloseWrite()
			conn.Close()
		}
	}()
	p, err := parser.Parse("ssh://test:local@"+ln.Addr().String(), "")
	if err != nil {
		t.Fatal(err)
	}
	tunnel, err := StartSSHTunnel(p, 5*time.Second, false)
	if err != nil {
		t.Fatal(err)
	}
	defer tunnel.Close()
	c, err := net.Dial("tcp4", fmt.Sprintf("127.0.0.1:%d", tunnel.LocalPort))
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	c.SetDeadline(time.Now().Add(8 * time.Second))
	c.Write([]byte{5, 1, 0, 5, 1, 0, 1, 127, 0, 0, 1, 0, 80})
	reply := make([]byte, 12)
	if _, err := io.ReadFull(c, reply); err != nil || reply[1] != 0 || reply[3] != 0 {
		t.Fatalf("%v %v", reply, err)
	}
	data := bytes.Repeat([]byte("abcd"), 1<<18)
	if _, err := c.Write(data); err != nil {
		t.Fatal(err)
	}
	c.(*net.TCPConn).CloseWrite()
	got, err := io.ReadAll(c)
	if err != nil || !bytes.Equal(data, got) {
		t.Fatalf("received %d bytes: %v", len(got), err)
	}
}

func TestSessionLoadAndFallback(t *testing.T) {
	a, b := new(ssh.Client), new(ssh.Client)
	tunnel := SSHTunnel{clients: []*ssh.Client{a, b}}
	chosen, weight := tunnel.reserve(nil)
	weight.Add(4)
	for range 4 {
		other, count := tunnel.reserve(nil)
		if other == chosen {
			t.Fatal("sent short stream to busy session")
		}
		count.Add(-1)
	}
	if fallback, _ := tunnel.reserve(chosen); fallback == chosen || fallback == nil {
		t.Fatal("invalid fallback")
	}
}

func TestAdaptiveFlowWindow(t *testing.T) {
	var w flowWindow
	if !w.update(time.Millisecond*100, 262144, 1, false) {
		t.Fatal("did not grow")
	}
	if w.update(time.Millisecond*400, 4096, 1, false) {
		t.Fatal("slow stream retained buffer")
	}
	if !w.update(time.Millisecond*500, 262144, 1, false) {
		t.Fatal("did not regrow")
	}
	if w.update(time.Millisecond*501, 100, 1, true) {
		t.Fatal("did not yield to interactive stream")
	}
	if w.update(time.Millisecond*550, 262144, 17, false) {
		t.Fatal("grew under load")
	}
}

func TestRetryLastStillUsable(t *testing.T) {
	a, b := new(ssh.Client), new(ssh.Client)
	tunnel := SSHTunnel{clients: []*ssh.Client{a, b}, retryLast: b, retryAfter: time.Now().Add(time.Minute)}
	if first, _ := tunnel.reserve(nil); first != a {
		t.Fatal("selected a failed transport first")
	}
	if second, _ := tunnel.reserve(a); second != b {
		t.Fatal("lost alternate session during cooldown")
	}
	tunnel.clients = []*ssh.Client{b}
	if last, _ := tunnel.reserve(nil); last != b {
		t.Fatal("ignored last remaining session")
	}
}
