package core

import (
	"crypto/sha256"
	"crypto/tls"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"strings"
	"time"

	"app.xenet.desktop/internal/model"
)

var adRules = []string{
	// Global web & mobile ad networks
	"domain:doubleclick.net", "domain:googlesyndication.com", "domain:googleadservices.com", "domain:adservice.google.com",
	"domain:pagead2.googlesyndication.com", "domain:tpc.googlesyndication.com", "domain:ads.youtube.com", "domain:ad.doubleclick.net",
	"domain:pubads.g.doubleclick.net", "domain:securepubads.g.doubleclick.net", "domain:ads.google.com", "domain:admob.com",
	"domain:ads-fa.spotify.com", "domain:adeventtracker.spotify.com", "domain:audio-ads.spotify.com", "domain:heads-fa.spotify.com",
	"domain:amazon-adsystem.com", "domain:aax.amazon-adsystem.com", "domain:an.facebook.com", "domain:ads.facebook.com",
	"domain:ads.instagram.com", "domain:ads.tiktok.com", "domain:analytics.tiktok.com", "domain:ads.twitter.com", "domain:ads-api.twitter.com",
	"domain:ads.reddit.com", "domain:events.reddit.com", "domain:ads.pinterest.com", "domain:ads.linkedin.com", "domain:ads.snapchat.com",
	"domain:bat.bing.com", "domain:ads.yahoo.com", "domain:an.yandex.ru", "domain:mc.yandex.ru",
	// Programmatic, native & popup/redirect ad networks
	"domain:taboola.com", "domain:outbrain.com", "domain:mgid.com", "domain:revcontent.com", "domain:criteo.com", "domain:adnxs.com",
	"domain:pubmatic.com", "domain:rubiconproject.com", "domain:openx.net", "domain:adsrvr.org", "domain:media.net", "domain:sharethrough.com",
	"domain:triplelift.com", "domain:casalemedia.com", "domain:popads.net", "domain:popcash.net", "domain:propellerads.com",
	"domain:adsterra.com", "domain:exoclick.com", "domain:juicyads.com", "domain:trafficjunky.net", "domain:clickadu.com",
	"domain:monetag.com", "domain:richads.com", "domain:galaksion.com", "domain:evadav.com", "domain:pushground.com", "domain:hilltopads.net",
	// Trackers & analytics
	"domain:google-analytics.com", "domain:googletagmanager.com", "domain:app-measurement.com", "domain:appsflyer.com",
	"domain:adjust.com", "domain:branch.io", "domain:kochava.com", "domain:singular.net", "domain:amplitude.com", "domain:mixpanel.com",
	"domain:hotjar.com", "domain:clarity.ms", "domain:scorecardresearch.com", "domain:quantserve.com", "domain:comscore.com",
	"domain:imrworldwide.com", "domain:demdex.net", "domain:omtrdc.net", "domain:bluekai.com", "domain:krxd.net",
	// Iranian web & mobile ad networks
	"domain:yektanet.com", "domain:tapsell.ir", "domain:adivery.com", "domain:sanjagh.pro", "domain:sabavision.com",
	"domain:kaprila.com", "domain:mediaad.org", "domain:najva.com", "domain:pushe.co", "domain:chabok.io",
	"domain:magnetadservices.com", "domain:adad.ir", "domain:deema.agency", "domain:anetwork.ir", "domain:clickyab.com",
	"domain:adnegah.net", "domain:faradid.ir", "domain:adtrace.io", "domain:metrix.ir",
	// High-confidence ad keywords
	"keyword:adservice.", "keyword:doubleclick", "keyword:googlesyndication", "keyword:adsystem.", "keyword:adserver.", "keyword:pagead",
}

// BuildParams controls Xray JSON generation.
type BuildParams struct {
	HTTPPort   int
	SocksPort  int
	Options    model.ConnectionOptions
	EnableTUN  bool
	HasGeosite bool
	CertSHA256 string
}

// NeedsCertPin returns true when a legacy TLS profile set allowInsecure=true without pcs/vcn.
func NeedsCertPin(p model.Profile) (bool, string, int, string) {
	if p.Protocol == "ssh" {
		return false, "", 0, ""
	}
	var outs []map[string]any
	if err := json.Unmarshal([]byte(p.Outbounds), &outs); err != nil || len(outs) == 0 {
		return false, "", 0, ""
	}
	ss, ok := outs[0]["streamSettings"].(map[string]any)
	if !ok {
		return false, "", 0, ""
	}
	sec, _ := ss["security"].(string)
	if !strings.EqualFold(sec, "tls") && !strings.EqualFold(sec, "xtls") {
		return false, "", 0, ""
	}
	tlsMap, ok := ss["tlsSettings"].(map[string]any)
	if !ok {
		return false, "", 0, ""
	}
	ai, _ := tlsMap["allowInsecure"].(bool)
	if !ai {
		return false, "", 0, ""
	}
	pcs, _ := tlsMap["pinnedPeerCertSha256"].(string)
	vcn, _ := tlsMap["verifyPeerCertByName"].(string)
	if strings.TrimSpace(pcs) != "" || strings.TrimSpace(vcn) != "" {
		return false, "", 0, ""
	}
	sni, _ := tlsMap["serverName"].(string)
	if strings.TrimSpace(sni) == "" {
		sni = p.Host
	}
	return true, p.Host, p.Port, sni
}

// FetchTLSCertSHA256 probes a legacy allowInsecure server's leaf certificate SHA-256 hex.
func FetchTLSCertSHA256(host string, port int, sni string, timeout time.Duration) string {
	if host == "" || port <= 0 {
		return ""
	}
	if timeout <= 0 {
		timeout = 4 * time.Second
	}
	dialer := &net.Dialer{Timeout: timeout}
	conn, err := tls.DialWithDialer(dialer, "tcp", net.JoinHostPort(host, fmt.Sprintf("%d", port)), &tls.Config{
		ServerName:         sni,
		InsecureSkipVerify: true, // Intentional probe to pin legacy allowInsecure cert
		MinVersion:         tls.VersionTLS12,
	})
	if err != nil {
		return ""
	}
	defer conn.Close()
	certs := conn.ConnectionState().PeerCertificates
	if len(certs) == 0 {
		return ""
	}
	sum := sha256.Sum256(certs[0].Raw)
	return hex.EncodeToString(sum[:])
}

// BuildForLocalSocks chains Xray (Ad Blocker, TUN/Proxy inbounds, sniffing) onto a local SSH SOCKS5 port.
func BuildForLocalSocks(sshSocksPort int, params BuildParams) (string, error) {
	outs, _ := json.Marshal([]map[string]any{
		{
			"protocol": "socks",
			"tag":      "proxy",
			"settings": map[string]any{
				"servers": []any{
					map[string]any{"address": "127.0.0.1", "port": sshSocksPort},
				},
			},
		},
	})
	local := model.Profile{
		ID:        "ssh-local",
		Name:      "SSH",
		Host:      "127.0.0.1",
		Port:      sshSocksPort,
		Protocol:  "socks",
		Outbounds: string(outs),
	}
	return Build(local, params)
}

// Build generates the full Xray-core JSON configuration string.
func Build(p model.Profile, params BuildParams) (string, error) {
	if params.HTTPPort < 1024 || params.HTTPPort > 65535 || params.SocksPort < 1024 || params.SocksPort > 65535 || params.HTTPPort == params.SocksPort {
		return "", errors.New("BAD_PORT")
	}
	var outs []map[string]any
	if err := json.Unmarshal([]byte(p.Outbounds), &outs); err != nil || len(outs) == 0 {
		return "", errors.New("NO_OUTBOUND")
	}
	applyOptions(&outs, params.Options)
	normalizeOutbounds(outs, params.CertSHA256)
	outs[0]["tag"] = "proxy"

	// Ensure TCP nodelay on compatible outbounds
	if tcpCompatible(outs[0]) {
		ss := ensureMap(outs[0], "streamSettings")
		sock := ensureMap(ss, "sockopt")
		if _, has := sock["tcpNoDelay"]; !has {
			sock["tcpNoDelay"] = true
		}
	}

	// Add direct outbound (for local/private traffic in TUN mode)
	outs = append(outs, map[string]any{"tag": "direct", "protocol": "freedom", "settings": map[string]any{}})

	var rules []any
	if params.Options.AdBlock {
		outs = append(outs, map[string]any{
			"tag":      "block",
			"protocol": "blackhole",
			"settings": map[string]any{"response": map[string]any{"type": "http"}},
		})
		blocked := make([]string, 0, len(adRules)+1)
		if params.HasGeosite {
			blocked = append(blocked, "geosite:category-ads-all")
		}
		blocked = append(blocked, adRules...)
		rules = append(rules, map[string]any{
			"type":        "field",
			"domain":      blocked,
			"outboundTag": "block",
		})
	}

	// Bypass private LAN IPs in TUN mode
	if params.EnableTUN {
		rules = append(rules, map[string]any{
			"type":        "field",
			"ip":          []string{"127.0.0.0/8", "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "169.254.0.0/16", "::1/128", "fc00::/7", "fe80::/10"},
			"outboundTag": "direct",
		})
	}

	inboundTags := []string{"http-local", "socks-local"}
	sniffing := map[string]any{
		"enabled":      true,
		"destOverride": []string{"http", "tls", "quic"},
		"routeOnly":    true,
	}

	inbounds := []any{
		map[string]any{
			"tag":      "http-local",
			"listen":   "127.0.0.1",
			"port":     params.HTTPPort,
			"protocol": "http",
			"settings": map[string]any{},
			"sniffing": sniffing,
		},
		map[string]any{
			"tag":      "socks-local",
			"listen":   "127.0.0.1",
			"port":     params.SocksPort,
			"protocol": "socks",
			"settings": map[string]any{"auth": "noauth", "udp": true},
			"sniffing": sniffing,
		},
	}

	if params.EnableTUN {
		mtu := params.Options.MTU
		if mtu < 1280 || mtu > 1500 {
			mtu = 1400
		}
		dnsList := []string{params.Options.DNS}
		if params.Options.AdBlock {
			dnsList = []string{"94.140.14.14", "94.140.15.15"}
		} else if len(dnsList) == 0 || dnsList[0] == "" {
			dnsList = []string{"1.1.1.1"}
		}
		inbounds = append(inbounds, map[string]any{
			"tag":      "tun-in",
			"protocol": "tun",
			"settings": map[string]any{
				"name":                   "xenet0",
				"mtu":                    mtu,
				"gateway":                []string{"172.19.0.1/30"},
				"dns":                    dnsList,
				"autoSystemRoutingTable": []string{"0.0.0.0/0"},
				"autoOutboundsInterface": "auto",
			},
			"sniffing": sniffing,
		})
		inboundTags = append(inboundTags, "tun-in")
	}

	rules = append(rules, map[string]any{
		"type":        "field",
		"inboundTag":  inboundTags,
		"outboundTag": "proxy",
	})

	domainStrategy := "AsIs"
	if params.Options.AdBlock {
		domainStrategy = "IPIfNonMatch"
	}

	cfg := map[string]any{
		"log": map[string]any{"loglevel": "warning"},
		"policy": map[string]any{
			"levels": map[string]any{
				"0": map[string]any{
					"handshake":    5,
					"connIdle":     300,
					"uplinkOnly":   1,
					"downlinkOnly": 1,
					"bufferSize":   32,
				},
			},
		},
		"inbounds":  inbounds,
		"outbounds": outs,
		"routing": map[string]any{
			"domainStrategy": domainStrategy,
			"rules":          rules,
		},
	}

	if params.Options.AdBlock {
		cfg["dns"] = map[string]any{"servers": []string{"94.140.14.14", "94.140.15.15"}}
	} else if params.EnableTUN && params.Options.DNS != "" {
		cfg["dns"] = map[string]any{"servers": []string{params.Options.DNS}}
	}

	raw, err := json.Marshal(cfg)
	if err != nil {
		return "", err
	}
	return string(raw), nil
}

func ensureMap(parent map[string]any, key string) map[string]any {
	if m, ok := parent[key].(map[string]any); ok {
		return m
	}
	m := map[string]any{}
	parent[key] = m
	return m
}

func tcpCompatible(ob map[string]any) bool {
	if p, _ := ob["protocol"].(string); p == "wireguard" {
		return false
	}
	ss, ok := ob["streamSettings"].(map[string]any)
	if !ok {
		return true
	}
	netType, _ := ss["network"].(string)
	switch netType {
	case "", "tcp", "raw", "ws", "grpc", "httpupgrade", "xhttp", "splithttp", "h2", "http":
		return true
	}
	return false
}

func muxCompatible(ob map[string]any) bool {
	p, _ := ob["protocol"].(string)
	if p != "vmess" && p != "vless" && p != "trojan" {
		return false
	}
	netType := "tcp"
	if ss, ok := ob["streamSettings"].(map[string]any); ok {
		if n, ok := ss["network"].(string); ok && n != "" {
			netType = n
		}
	}
	if netType != "tcp" && netType != "raw" && netType != "ws" {
		return false
	}
	b, _ := json.Marshal(ob)
	return !strings.Contains(string(b), "xtls-rprx")
}

func fragmentCompatible(ob map[string]any) bool {
	ss, ok := ob["streamSettings"].(map[string]any)
	if !ok {
		return false
	}
	if sec, _ := ss["security"].(string); sec != "tls" {
		return false
	}
	netType, _ := ss["network"].(string)
	if netType != "" && netType != "tcp" && netType != "raw" && netType != "ws" {
		return false
	}
	if sock, ok := ss["sockopt"].(map[string]any); ok {
		if dp, _ := sock["dialerProxy"].(string); dp != "" {
			return false
		}
	}
	return true
}

func applyOptions(outs *[]map[string]any, opts model.ConnectionOptions) {
	p := (*outs)[0]
	if opts.Mux == "off" {
		p["mux"] = map[string]any{"enabled": false}
	} else if opts.Mux == "on" && muxCompatible(p) {
		c := opts.Concurrency
		if c < 1 || c > 16 {
			c = 4
		}
		p["mux"] = map[string]any{"enabled": true, "concurrency": c, "xudpConcurrency": -1}
	}
	if opts.Fragment == "tlshello" && fragmentCompatible(p) {
		tag := "xenet-fragment"
		ss := ensureMap(p, "streamSettings")
		sock := ensureMap(ss, "sockopt")
		sock["dialerProxy"] = tag
		fSize := opts.FragmentSize
		if fSize == "" {
			fSize = "100-200"
		}
		fDelay := opts.FragmentDelay
		if fDelay == "" {
			fDelay = "10-20"
		}
		*outs = append(*outs, map[string]any{
			"tag":      tag,
			"protocol": "freedom",
			"settings": map[string]any{
				"fragment": map[string]any{
					"packets":  "tlshello",
					"length":   fSize,
					"interval": fDelay,
				},
			},
		})
	}
	if opts.KeepAlive == "on" && tcpCompatible(p) {
		ss := ensureMap(p, "streamSettings")
		sock := ensureMap(ss, "sockopt")
		sock["tcpKeepAliveIdle"] = 45
		sock["tcpKeepAliveInterval"] = 15
	}
}

func normalizeOutbounds(outs []map[string]any, certSHA256 string) {
	for i, ob := range outs {
		proto, _ := ob["protocol"].(string)
		if set, ok := ob["settings"].(map[string]any); ok && (proto == "vless" || proto == "vmess") {
			if vnext, ok := set["vnext"].([]any); ok {
				for _, item := range vnext {
					srv, ok := item.(map[string]any)
					if !ok {
						continue
					}
					users, ok := srv["users"].([]any)
					if !ok {
						continue
					}
					for _, uItem := range users {
						u, ok := uItem.(map[string]any)
						if !ok {
							continue
						}
						if proto == "vless" {
							if enc, _ := u["encryption"].(string); strings.TrimSpace(enc) == "" {
								u["encryption"] = "none"
							}
							if fl, ok := u["flow"].(string); ok && strings.TrimSpace(fl) == "" {
								delete(u, "flow")
							}
						} else if proto == "vmess" {
							if scy, _ := u["security"].(string); strings.TrimSpace(scy) == "" {
								u["security"] = "auto"
							}
						}
					}
				}
			}
		}
		ss, ok := ob["streamSettings"].(map[string]any)
		if !ok {
			continue
		}
		if netType, _ := ss["network"].(string); strings.EqualFold(netType, "splithttp") {
			ss["network"] = "xhttp"
			if sp, has := ss["splithttpSettings"]; has {
				if _, hasX := ss["xhttpSettings"]; !hasX {
					ss["xhttpSettings"] = sp
				}
				delete(ss, "splithttpSettings")
			}
		}
		if sec, _ := ss["security"].(string); strings.EqualFold(sec, "xtls") {
			ss["security"] = "tls"
		}
		if tlsMap, ok := ss["tlsSettings"].(map[string]any); ok {
			delete(tlsMap, "allowInsecure")
			if legacyNames, ok := tlsMap["verifyPeerCertInNames"].([]any); ok {
				if cur, _ := tlsMap["verifyPeerCertByName"].(string); strings.TrimSpace(cur) == "" {
					var parts []string
					for _, n := range legacyNames {
						if s, ok := n.(string); ok && strings.TrimSpace(s) != "" {
							parts = append(parts, strings.TrimSpace(s))
						}
					}
					if len(parts) > 0 {
						tlsMap["verifyPeerCertByName"] = strings.Join(parts, ",")
					}
				}
				delete(tlsMap, "verifyPeerCertInNames")
			}
			for _, k := range []string{"pinnedPeerCertSha256", "verifyPeerCertByName", "echConfigList", "fingerprint"} {
				if s, ok := tlsMap[k].(string); ok && strings.TrimSpace(s) == "" {
					delete(tlsMap, k)
				}
			}
			if i == 0 && strings.TrimSpace(certSHA256) != "" {
				if _, has := tlsMap["pinnedPeerCertSha256"]; !has {
					tlsMap["pinnedPeerCertSha256"] = strings.ToLower(strings.TrimSpace(certSHA256))
				}
			}
		}
		if rMap, ok := ss["realitySettings"].(map[string]any); ok {
			delete(rMap, "allowInsecure")
			if s, ok := rMap["mldsa65Verify"].(string); ok && strings.TrimSpace(s) == "" {
				delete(rMap, "mldsa65Verify")
			}
		}
	}
}
