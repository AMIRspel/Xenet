package parser

import (
	"encoding/base64"
	"encoding/json"
	"strings"
	"testing"
)

func TestModernVlessXhttpEncryptionAndVcn(t *testing.T) {
	uri := "vless://35c82fe9-f49f-4331-8d7f-f4b1068ef8a4@k0911m.v2xenet.site:443?vcn=default.ssl.fastly.net&mode=packet-up&path=%2F8um9iv8unr&security=tls&alpn=h2&encryption=mlkem768x25519plus.native.0rtt.glz9sw6zy71Ypaen0KrqSQxVt1w5uF0NMh5DNonxdWQ&insecure=0&host=aomo9o0y8es2.global.ssl.fastly.net&fp=firefox&type=xhttp&allowInsecure=0&sni=cdn.akamai.steamstatic.com#FastlyXHTTP"
	p, err := Parse(uri, "")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if p.Protocol != "vless" || p.Host != "k0911m.v2xenet.site" || p.Port != 443 || p.Name != "FastlyXHTTP" {
		t.Fatalf("unexpected profile: %+v", p)
	}
	var outs []map[string]any
	if err := json.Unmarshal([]byte(p.Outbounds), &outs); err != nil {
		t.Fatalf("invalid outbounds json: %v", err)
	}
	ss := outs[0]["streamSettings"].(map[string]any)
	if ss["network"] != "xhttp" {
		t.Fatalf("expected xhttp, got %v", ss["network"])
	}
	tls := ss["tlsSettings"].(map[string]any)
	if tls["verifyPeerCertByName"] != "default.ssl.fastly.net" {
		t.Fatalf("expected vcn, got %v", tls["verifyPeerCertByName"])
	}
	if _, has := tls["allowInsecure"]; has {
		t.Fatalf("allowInsecure should not be set when 0")
	}
}

func TestNonTlsVlessHttpUpgrade(t *testing.T) {
	uri := "vless://35c82fe9-f49f-4331-8d7f-f4b1068ef8a4@wifiyj2f.v2xenet.site:2052?path=%2F&security=&encryption=none&host=irancell-de.v2xenet.site&type=httpupgrade#%F0%9F%87%A9%F0%9F%87%AA%20irancell%2Fwifi%202"
	p, err := Parse(uri, "")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if p.Port != 2052 || p.Host != "wifiyj2f.v2xenet.site" {
		t.Fatalf("unexpected host/port: %+v", p)
	}
	var outs []map[string]any
	_ = json.Unmarshal([]byte(p.Outbounds), &outs)
	ss := outs[0]["streamSettings"].(map[string]any)
	if ss["network"] != "httpupgrade" || ss["security"] != "none" {
		t.Fatalf("unexpected stream: %+v", ss)
	}
}

func TestNpvtSshImport(t *testing.T) {
	b64 := func(s string) string { return base64.StdEncoding.EncodeToString([]byte(s)) }
	raw, _ := json.Marshal(map[string]any{
		"remarks":     "npvs1:" + b64("NPV Node"),
		"sshHost":     "npvs1:" + b64("ssh.example.test"),
		"sshPort":     2255,
		"sshUsername": "npvs1:" + b64("alice"),
		"sshPassword": "npvs1:" + b64("secret"),
	})
	uri := "npvt-ssh://" + b64(string(raw))
	p, err := Parse(uri, "")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if p.Protocol != "ssh" || p.Name != "NPV Node" || p.Host != "ssh.example.test" || p.Port != 2255 {
		t.Fatalf("unexpected ssh profile: %+v", p)
	}
}

func TestMultiLineBatchSkipsUnsupported(t *testing.T) {
	sub := "# info\nhysteria2://pass@h.test:443#Skip\nvless://11111111-1111-4111-8111-111111111111@ok.test:443?security=tls#Keep\n"
	rows, err := Batch(sub, "g1")
	if err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
	if len(rows) != 1 || rows[0].Name != "Keep" {
		t.Fatalf("unexpected rows: %+v", rows)
	}
}

func TestSSHGatewayImport(t *testing.T) {
	for _, uri := range []string{"ssh://test:password@example.org:22?udpgwPort=7301", "npvt-ssh://" + base64.StdEncoding.EncodeToString([]byte(`{"sshHost":"example.org","sshUsername":"test","sshPassword":"password","udpgwPort":7301}`))} {
		ps, err := Batch(uri, "")
		if err != nil || len(ps) != 1 || !strings.Contains(ps[0].Outbounds, `"udpgwPort":7301`) {
			t.Fatal("gateway import", err)
		}
	}
}
