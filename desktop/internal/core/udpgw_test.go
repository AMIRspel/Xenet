package core

import (
	"bytes"
	"encoding/binary"
	"encoding/json"
	"io"
	"net"
	"strings"
	"testing"
	"time"

	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/parser"
)

func TestVisionUDPAndExplicitMux(t *testing.T) {
	profiles, err := parser.Batch("vless://11111111-1111-4111-8111-111111111111@example.org:443?security=tls&flow=xtls-rprx-vision", "")
	if err != nil {
		t.Fatal(err)
	}
	cfg, err := Build(profiles[0], BuildParams{HTTPPort: 12345, SocksPort: 12346, Options: model.DefaultOptions()})
	if err != nil || !strings.Contains(cfg, "xtls-rprx-vision-udp443") || strings.Contains(profiles[0].Outbounds, "vision-udp443") {
		t.Fatal("vision override", err)
	}
	mux := map[string]any{"enabled": true}
	out := []map[string]any{{"protocol": "vmess", "mux": mux}}
	normalizeOutbounds(out, "")
	if mux["xudpProxyUDP443"] != "allow" {
		t.Fatal(mux)
	}
	mux["xudpProxyUDP443"] = "reject"
	normalizeOutbounds(out, "")
	if mux["xudpProxyUDP443"] != "reject" {
		t.Fatal(mux)
	}
}

func TestSSHDNS(t *testing.T) {
	cfg, err := BuildForLocalSocks(9001, BuildParams{HTTPPort: 12345, SocksPort: 12346, EnableTUN: true, Options: model.DefaultOptions()})
	if err != nil {
		t.Fatal(err)
	}
	var c struct {
		DNS     struct{ Servers []string }
		Routing struct {
			Rules []struct {
				InboundTag                 []string
				OutboundTag, Network, Port string
			}
		}
	}
	if err = json.Unmarshal([]byte(cfg), &c); err != nil {
		t.Fatal(err)
	}
	r := c.Routing.Rules
	if len(c.DNS.Servers) != 3 || c.DNS.Servers[2] != "https://1.1.1.1/dns-query" || c.DNS.Servers[0] != "tcp://1.1.1.1" || r[0].OutboundTag != "proxy" || r[1].Port != "53" || r[1].Network != "udp" || r[1].OutboundTag != "ssh-dns" {
		t.Fatal(c)
	}
}

func TestGatewayAssociation(t *testing.T) {
	ctrl, local := net.Pipe()
	defer ctrl.Close()
	bridge, remote := net.Pipe()
	defer remote.Close()
	deadline := time.Now().Add(3 * time.Second)
	ctrl.SetDeadline(deadline)
	remote.SetDeadline(deadline)
	done := make(chan struct{})
	go func() { defer close(done); defer local.Close(); serveGateway(local, bridge, func() {}) }()
	reply := make([]byte, 10)
	if _, err := io.ReadFull(ctrl, reply); err != nil {
		t.Fatal(err)
	}
	udp, err := net.DialUDP("udp4", nil, &net.UDPAddr{IP: reply[4:8], Port: int(binary.BigEndian.Uint16(reply[8:]))})
	if err != nil {
		t.Fatal(err)
	}
	defer udp.Close()
	udp.SetDeadline(deadline)
	for i := 0; i < 3; i++ {
		data := []byte{0, 0, 0, 1, 1, 2, 3, 4, 1, 187, 9, 10}
		flags := byte(0)
		if i == 0 {
			flags = 2
		}
		if i == 2 {
			data = make([]byte, 23)
			data[3] = 4
			data[19] = 1
			flags = 10
		}
		if _, err = udp.Write(data); err != nil {
			t.Fatal(err)
		}
		frame := make([]byte, len(data)+1)
		if _, err = io.ReadFull(remote, frame); err != nil {
			t.Fatal(err)
		}
		if int(binary.LittleEndian.Uint16(frame)) != len(data)-1 || frame[2] != flags || !bytes.Equal(frame[5:], data[4:]) {
			t.Fatal(frame)
		}
		frame[2] &= 8
		if _, err = remote.Write(frame); err != nil {
			t.Fatal(err)
		}
		got := make([]byte, 80)
		n, err := udp.Read(got)
		if err != nil || !bytes.Equal(data, got[:n]) {
			t.Fatal(got[:n], err)
		}
	}
	ctrl.Close()
	select {
	case <-done:
	case <-time.After(time.Second):
		t.Fatal("UDP association leaked")
	}
}

func TestGatewayRotationAndReuse(t *testing.T) {
	var routes gatewayRoutes
	storage := make([]byte, 1501)
	send := func(port int) byte {
		packet := storage[1:]
		copy(packet, []byte{0, 0, 0, 1, 127, 0, 0, 1})
		binary.BigEndian.PutUint16(packet[8:], uint16(port))
		packet[10] = 77
		frame := routes.encode(packet, storage)
		if len(frame) != 1501 || frame[11] != 77 || binary.BigEndian.Uint16(frame[9:11]) != uint16(port) {
			t.Fatal("corrupt in-place frame")
		}
		return frame[2]
	}
	for i := 1; i <= 1024; i++ {
		if send(i) != 2 {
			t.Fatal("no rebind", i)
		}
		if send(1) != 0 {
			t.Fatal("active route was evicted")
		}
	}
	if len(routes.byPeer) != 256 || routes.recent.Len() != 256 || send(2) != 2 {
		t.Fatal("invalid route bound")
	}
	if n := testing.AllocsPerRun(100, func() { send(2) }); n != 0 {
		t.Fatal(n, "allocations per packet")
	}
}
