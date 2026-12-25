package core

import (
	"encoding/json"
	"testing"

	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/parser"
)

func TestBuildWithTunAndRoutingOptions(t *testing.T) {
	p, err := parser.Parse("vless://35c82fe9-f49f-4331-8d7f-f4b1068ef8a4@k0911m.v2xenet.site:443?vcn=default.ssl.fastly.net&mode=packet-up&path=%2F8um9iv8unr&security=tls&alpn=h2&encryption=mlkem768x25519plus.native.0rtt.glz9sw6zy71Ypaen0KrqSQxVt1w5uF0NMh5DNonxdWQ&host=aomo9o0y8es2.global.ssl.fastly.net&fp=firefox&type=xhttp&sni=cdn.akamai.steamstatic.com#Test", "")
	if err != nil {
		t.Fatal(err)
	}
	opts := model.DefaultOptions()
	opts.BypassIran = true
	opts.TCPFastOpen = true
	opts.DomainStrategy = "IPIfNonMatch"
	opts.Mode = "tun"
	raw, err := Build(p, BuildParams{
		HTTPPort:   21001,
		SocksPort:  21002,
		Options:    opts,
		EnableTUN:  true,
		HasGeosite: true,
	})
	if err != nil {
		t.Fatal(err)
	}
	var cfg map[string]any
	if err := json.Unmarshal([]byte(raw), &cfg); err != nil {
		t.Fatal(err)
	}
	inbounds := cfg["inbounds"].([]any)
	if len(inbounds) != 3 {
		t.Fatalf("expected 3 inbounds (http, socks, tun), got %d", len(inbounds))
	}
	tunIn := inbounds[2].(map[string]any)
	if tunIn["protocol"] != "tun" {
		t.Fatalf("expected tun inbound, got %v", tunIn["protocol"])
	}
	routing := cfg["routing"].(map[string]any)
	if routing["domainStrategy"] != "IPIfNonMatch" {
		t.Fatalf("expected IPIfNonMatch, got %v", routing["domainStrategy"])
	}
	if _, hasDNS := cfg["dns"]; !hasDNS {
		t.Fatalf("expected dns config in TUN mode")
	}
}

func TestLegacyAllowInsecureStrippedAndPinned(t *testing.T) {
	p, err := parser.Parse("vless://11111111-1111-4111-8111-111111111111@old.test:443?security=tls&type=splithttp&allowInsecure=1&sni=sni.test#Old", "")
	if err != nil {
		t.Fatal(err)
	}
	needs, host, port, sni := NeedsCertPin(p)
	if !needs || host != "old.test" || port != 443 || sni != "sni.test" {
		t.Fatalf("unexpected NeedsCertPin: %v %s %d %s", needs, host, port, sni)
	}
	raw, err := Build(p, BuildParams{
		HTTPPort:   21001,
		SocksPort:  21002,
		Options:    model.DefaultOptions(),
		CertSHA256: "ABCDEF012345",
	})
	if err != nil {
		t.Fatal(err)
	}
	var cfg map[string]any
	_ = json.Unmarshal([]byte(raw), &cfg)
	ob := cfg["outbounds"].([]any)[0].(map[string]any)
	ss := ob["streamSettings"].(map[string]any)
	if ss["network"] != "xhttp" {
		t.Fatalf("expected splithttp -> xhttp, got %v", ss["network"])
	}
	tls := ss["tlsSettings"].(map[string]any)
	if _, has := tls["allowInsecure"]; has {
		t.Fatalf("allowInsecure must be stripped")
	}
	if tls["pinnedPeerCertSha256"] != "abcdef012345" {
		t.Fatalf("expected pinned cert, got %v", tls["pinnedPeerCertSha256"])
	}
}

func TestMediaAndDNSRouting(t *testing.T) {
	for _, proto := range []string{"vmess", "vless", "trojan"} {
		opts := model.DefaultOptions()
		opts.Mux = "on"
		opts.MTU = 1280
		p := model.Profile{Protocol: proto, Outbounds: `[{"protocol":"` + proto + `","settings":{}}]`}
		raw, err := Build(p, BuildParams{Options: opts, HTTPPort: 12345, SocksPort: 12346})
		if err != nil {
			t.Fatal(err)
		}
		var cfg struct {
			Outbounds []map[string]any
			DNS       struct{ Servers []string }
			Routing   struct{ Rules []map[string]any }
			Policy    struct {
				Levels map[string]struct{ BufferSize int }
			}
		}
		if err = json.Unmarshal([]byte(raw), &cfg); err != nil {
			t.Fatal(err)
		}
		last := cfg.Outbounds[len(cfg.Outbounds)-1]
		if last["tag"] != "xenet-media" || last["mux"] != nil || cfg.Outbounds[0]["mux"] == nil || last["protocol"] != proto {
			t.Fatal(raw)
		}
		rules := cfg.Routing.Rules
		if rules[len(rules)-2]["network"] != "udp" || rules[0]["outboundTag"] != "proxy" || rules[1]["outboundTag"] != "xenet-dns" || len(cfg.DNS.Servers) != 2 || cfg.Policy.Levels["0"].BufferSize != 64 {
			t.Fatal(raw)
		}
	}
}
