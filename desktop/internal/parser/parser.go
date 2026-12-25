package parser

import (
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"net/url"
	"strconv"
	"strings"

	"app.xenet.desktop/internal/model"
)

const MaxProfiles = 200

func newID() string {
	b := make([]byte, 16)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

func decodeB64(s string) (string, error) {
	s = strings.TrimSpace(s)
	s = strings.ReplaceAll(s, "-", "+")
	s = strings.ReplaceAll(s, "_", "/")
	s = strings.Map(func(r rune) rune {
		if r == ' ' || r == '\n' || r == '\r' || r == '\t' {
			return -1
		}
		return r
	}, s)
	if mod := len(s) % 4; mod != 0 {
		s += strings.Repeat("=", 4-mod)
	}
	b, err := base64.StdEncoding.DecodeString(s)
	if err != nil {
		return "", errors.New("BAD_BASE64")
	}
	return string(b), nil
}

func decodeURI(s string) string {
	// Preserve literal '+' while decoding %XX escapes
	s = strings.ReplaceAll(s, "+", "%2B")
	out, err := url.QueryUnescape(s)
	if err != nil {
		return s
	}
	return out
}

func npvsDecode(s string) string {
	if strings.HasPrefix(s, "npvs1:") {
		if dec, err := decodeB64(s[6:]); err == nil {
			return dec
		}
	}
	return s
}

func parseQuery(raw string) map[string]string {
	m := map[string]string{}
	qi := strings.IndexByte(raw, '?')
	if qi < 0 {
		return m
	}
	q := raw[qi+1:]
	if hi := strings.IndexByte(q, '#'); hi >= 0 {
		q = q[:hi]
	}
	for _, part := range strings.Split(q, "&") {
		if part == "" {
			continue
		}
		kv := strings.SplitN(part, "=", 2)
		k := decodeURI(kv[0])
		v := ""
		if len(kv) == 2 {
			v = decodeURI(kv[1])
		}
		m[k] = v
	}
	return m
}

func qval(q map[string]string, key, def string) string {
	if v, ok := q[key]; ok && v != "" {
		return v
	}
	return def
}

func isTruthy(s string) bool {
	return s == "1" || strings.EqualFold(s, "true")
}

func parsePort(s string) (int, error) {
	p, err := strconv.Atoi(strings.TrimSpace(s))
	if err != nil || p <= 0 || p > 65535 {
		return 0, errors.New("BAD_PORT")
	}
	return p, nil
}

func allowedProtocol(p string) bool {
	switch p {
	case "vmess", "vless", "trojan", "shadowsocks", "socks", "http", "wireguard", "ssh":
		return true
	}
	return false
}

// Batch parses a single config, multi-line config list, or base64 subscription payload.
func Batch(input, group string) ([]model.Profile, error) {
	input = strings.TrimSpace(input)
	if input == "" {
		return nil, errors.New("EMPTY_INPUT")
	}
	if len(input) > 4*1024*1024 {
		return nil, errors.New("INPUT_TOO_LARGE")
	}
	if strings.HasPrefix(input, "{") {
		p, err := Parse(input, group)
		if err != nil {
			return nil, err
		}
		return []model.Profile{p}, nil
	}
	if !strings.Contains(input, "://") {
		dec, err := decodeB64(input)
		if err != nil {
			return nil, err
		}
		input = strings.TrimSpace(dec)
	}
	var lines []string
	for _, l := range strings.Split(strings.ReplaceAll(input, "\r\n", "\n"), "\n") {
		t := strings.TrimSpace(l)
		if t == "" || strings.HasPrefix(t, "#") || strings.HasPrefix(t, "//") {
			continue
		}
		lines = append(lines, t)
	}
	if len(lines) == 0 {
		return nil, errors.New("EMPTY_INPUT")
	}
	multi := len(lines) > 1
	var rows []model.Profile
	var firstErr error
	for _, line := range lines {
		if len(rows) >= MaxProfiles {
			break
		}
		p, err := Parse(line, group)
		if err != nil {
			if !multi {
				return nil, err
			}
			if firstErr == nil {
				firstErr = err
			}
			continue
		}
		rows = append(rows, p)
	}
	if len(rows) == 0 {
		if firstErr != nil {
			return nil, firstErr
		}
		return nil, errors.New("EMPTY_INPUT")
	}
	return rows, nil
}

// Parse converts a single share URI or outbound JSON into a Profile.
func Parse(raw, group string) (model.Profile, error) {
	raw = strings.TrimSpace(raw)
	if len(raw) > 65536 {
		return model.Profile{}, errors.New("INPUT_TOO_LARGE")
	}
	name := ""
	if hi := strings.IndexByte(raw, '#'); hi >= 0 {
		name = decodeURI(raw[hi+1:])
	}

	var host, protocol string
	var port int
	var outs []map[string]any

	if strings.HasPrefix(raw, "{") {
		var root map[string]any
		if err := json.Unmarshal([]byte(raw), &root); err != nil {
			return model.Profile{}, errors.New("BAD_JSON")
		}
		if _, has := root["outbounds"]; has {
			if arr, ok := root["outbounds"].([]any); ok {
				for _, item := range arr {
					if m, ok := item.(map[string]any); ok {
						outs = append(outs, m)
					}
				}
			}
		} else {
			outs = []map[string]any{root}
		}
		if len(outs) == 0 {
			return model.Profile{}, errors.New("NO_OUTBOUND")
		}
		ob := outs[0]
		protocol, _ = ob["protocol"].(string)
		if !allowedProtocol(protocol) {
			return model.Profile{}, errors.New("UNSUPPORTED_PROTOCOL")
		}
		if r, ok := root["remarks"].(string); ok && r != "" {
			name = r
		} else if n, ok := root["name"].(string); ok && n != "" {
			name = n
		} else if name == "" {
			name = "Xray JSON"
		}
		if set, ok := ob["settings"].(map[string]any); ok {
			if protocol == "ssh" || (protocol == "vless" && set["address"] != nil && set["vnext"] == nil) {
				host, _ = set["address"].(string)
				if pf, ok := set["port"].(float64); ok {
					port = int(pf)
				}
			} else {
				var srvs []any
				if v, ok := set["vnext"].([]any); ok {
					srvs = v
				} else if s, ok := set["servers"].([]any); ok {
					srvs = s
				}
				if len(srvs) > 0 {
					if first, ok := srvs[0].(map[string]any); ok {
						host, _ = first["address"].(string)
						if pf, ok := first["port"].(float64); ok {
							port = int(pf)
						}
					}
				}
			}
		}
	} else if strings.HasPrefix(strings.ToLower(raw), "npvt-ssh://") {
		enc := strings.SplitN(raw[11:], "#", 2)[0]
		dec, err := decodeB64(enc)
		if err != nil {
			return model.Profile{}, err
		}
		var v map[string]any
		if err := json.Unmarshal([]byte(dec), &v); err != nil {
			return model.Profile{}, errors.New("BAD_JSON")
		}
		str := func(k string) string {
			if s, ok := v[k].(string); ok {
				return npvsDecode(s)
			}
			return ""
		}
		host = strings.TrimSpace(str("sshHost"))
		if pf, ok := v["sshPort"].(float64); ok && pf > 0 {
			port = int(pf)
		} else {
			port = 22
		}
		if host == "" || strings.ContainsAny(host, "/ ") {
			return model.Profile{}, errors.New("BAD_HOST")
		}
		sshUser := strings.TrimSpace(str("sshUsername"))
		sshPass := str("sshPassword")
		sshKey := str("sshPrivateKey")
		sshPhrase := str("sshPrivateKeyPassphrase")
		sni := strings.TrimSpace(str("sni"))
		remarks := strings.TrimSpace(str("remarks"))
		if sshUser == "" || (sshPass == "" && sshKey == "") {
			return model.Profile{}, errors.New("BAD_SSH_AUTH")
		}
		protocol = "ssh"
		if name == "" {
			if remarks != "" {
				name = remarks
			} else {
				name = "SSH · " + host
			}
		}
		sshSet := map[string]any{
			"address":  host,
			"port":     port,
			"user":     sshUser,
			"password": sshPass,
		}
		if sshKey != "" {
			sshSet["privateKey"] = sshKey
		}
		if sshPhrase != "" {
			sshSet["passphrase"] = sshPhrase
		}
		if sni != "" {
			sshSet["sni"] = sni
		}
		ug := strings.TrimSpace(str("udpgwPort"))
		if raw, ok := v["udpgwPort"].(float64); ok {
			ug = fmt.Sprint(raw)
		}
		if ug != "" && ug != "0" {
			n, err := parsePort(ug)
			if err != nil {
				return model.Profile{}, err
			}
			sshSet["udpgwPort"] = n
		}
		outs = []map[string]any{{"protocol": "ssh", "tag": "proxy", "settings": sshSet}}
	} else if strings.HasPrefix(strings.ToLower(raw), "vmess://") {
		enc := strings.SplitN(raw[8:], "#", 2)[0]
		dec, err := decodeB64(enc)
		if err != nil {
			return model.Profile{}, err
		}
		var v map[string]any
		if err := json.Unmarshal([]byte(dec), &v); err != nil {
			return model.Profile{}, errors.New("BAD_JSON")
		}
		str := func(k string) string {
			if val, ok := v[k]; ok && val != nil {
				return fmt.Sprintf("%v", val)
			}
			return ""
		}
		host = strings.TrimSpace(str("add"))
		p, err := parsePort(str("port"))
		if err != nil {
			return model.Profile{}, err
		}
		port = p
		protocol = "vmess"
		if name == "" {
			name = str("ps")
			if name == "" {
				name = "VMess"
			}
		}
		aid, _ := strconv.Atoi(str("aid"))
		scy := str("scy")
		if scy == "" {
			scy = "auto"
		}
		q := map[string]string{
			"type":     str("net"),
			"security": str("tls"),
		}
		if ht := str("type"); ht != "" {
			q["headerType"] = ht
		}
		for _, k := range []string{"host", "path", "sni", "fp", "alpn", "vcn", "pcs", "ech", "mode", "serviceName", "authority", "extra", "seed", "allowInsecure", "insecure"} {
			if val := str(k); val != "" {
				q[k] = val
			}
		}
		ss, err := buildStream(q)
		if err != nil {
			return model.Profile{}, err
		}
		ob := map[string]any{
			"protocol": "vmess",
			"tag":      "proxy",
			"settings": map[string]any{
				"vnext": []any{
					map[string]any{
						"address": host,
						"port":    port,
						"users": []any{
							map[string]any{
								"id":       str("id"),
								"alterId":  aid,
								"security": scy,
							},
						},
					},
				},
			},
			"streamSettings": ss,
		}
		outs = []map[string]any{ob}
	} else {
		sc := strings.Index(raw, "://")
		if sc < 1 {
			return model.Profile{}, errors.New("BAD_SCHEME")
		}
		scheme := strings.ToLower(raw[:sc])
		body := raw[sc+3:]
		q := parseQuery(raw)
		authority := body
		if idx := strings.IndexAny(authority, "?#"); idx >= 0 {
			authority = authority[:idx]
		}
		if (scheme == "ss" || scheme == "ssh") && !strings.Contains(authority, "@") {
			if dec, err := decodeB64(authority); err == nil && strings.Contains(dec, "@") {
				authority = dec
			}
		}
		at := strings.LastIndexByte(authority, '@')
		user := ""
		endpoint := authority
		if at >= 0 {
			user = authority[:at]
			endpoint = authority[at+1:]
		}
		endpoint = strings.TrimSuffix(endpoint, "/")
		if strings.HasPrefix(endpoint, "[") {
			closeIdx := strings.IndexByte(endpoint, ']')
			if closeIdx < 0 {
				return model.Profile{}, errors.New("BAD_HOST")
			}
			host = endpoint[1:closeIdx]
			rest := endpoint[closeIdx+1:]
			if len(rest) > 0 {
				if rest[0] != ':' {
					return model.Profile{}, errors.New("BAD_HOST")
				}
				p, err := parsePort(rest[1:])
				if err != nil {
					return model.Profile{}, err
				}
				port = p
			} else if scheme == "ssh" {
				port = 22
			} else {
				return model.Profile{}, errors.New("BAD_HOST")
			}
		} else {
			colon := strings.LastIndexByte(endpoint, ':')
			if colon < 1 {
				if scheme == "ssh" {
					host = endpoint
					port = 22
				} else {
					return model.Profile{}, errors.New("BAD_HOST")
				}
			} else {
				host = endpoint[:colon]
				p, err := parsePort(endpoint[colon+1:])
				if err != nil {
					return model.Profile{}, err
				}
				port = p
			}
		}
		if host == "" || strings.ContainsAny(host, "/ ") {
			return model.Profile{}, errors.New("BAD_HOST")
		}

		var ob map[string]any
		switch scheme {
		case "vless":
			protocol = "vless"
			u := map[string]any{
				"id":         decodeURI(user),
				"encryption": qval(q, "encryption", "none"),
			}
			if fl := qval(q, "flow", ""); fl != "" {
				u["flow"] = fl
			}
			ob = map[string]any{
				"protocol": "vless",
				"tag":      "proxy",
				"settings": map[string]any{
					"vnext": []any{
						map[string]any{
							"address": host,
							"port":    port,
							"users":   []any{u},
						},
					},
				},
			}
		case "trojan":
			protocol = "trojan"
			if _, ok := q["security"]; !ok {
				q["security"] = "tls"
			}
			ob = map[string]any{
				"protocol": "trojan",
				"tag":      "proxy",
				"settings": map[string]any{
					"servers": []any{
						map[string]any{
							"address":  host,
							"port":     port,
							"password": decodeURI(user),
						},
					},
				},
			}
		case "ss":
			protocol = "shadowsocks"
			if _, ok := q["plugin"]; ok {
				return model.Profile{}, errors.New("SS_PLUGIN_UNSUPPORTED")
			}
			auth := decodeURI(user)
			if !strings.Contains(auth, ":") {
				dec, err := decodeB64(auth)
				if err != nil {
					return model.Profile{}, errors.New("BAD_SS_AUTH")
				}
				auth = dec
			}
			c := strings.IndexByte(auth, ':')
			if c < 1 {
				return model.Profile{}, errors.New("BAD_SS_AUTH")
			}
			ob = map[string]any{
				"protocol": "shadowsocks",
				"tag":      "proxy",
				"settings": map[string]any{
					"servers": []any{
						map[string]any{
							"address":  host,
							"port":     port,
							"method":   auth[:c],
							"password": auth[c+1:],
						},
					},
				},
			}
		case "socks", "socks5", "http", "https":
			if strings.HasPrefix(scheme, "socks") {
				protocol = "socks"
			} else {
				protocol = "http"
			}
			srv := map[string]any{"address": host, "port": port}
			if user != "" {
				pair := strings.SplitN(decodeURI(user), ":", 2)
				if len(pair) != 2 {
					return model.Profile{}, errors.New("BAD_PROXY_AUTH")
				}
				srv["users"] = []any{map[string]any{"user": pair[0], "pass": pair[1]}}
			}
			if scheme == "https" {
				q["security"] = "tls"
			}
			ob = map[string]any{
				"protocol": protocol,
				"tag":      "proxy",
				"settings": map[string]any{"servers": []any{srv}},
			}
		case "ssh":
			protocol = "ssh"
			sshAuth := decodeURI(user)
			if !strings.Contains(sshAuth, ":") && q["password"] == "" && q["privateKey"] == "" {
				if dec, err := decodeB64(sshAuth); err == nil && strings.Contains(dec, ":") {
					sshAuth = dec
				}
			}
			sshUser := sshAuth
			sshPass := qval(q, "password", "")
			if idx := strings.IndexByte(sshAuth, ':'); idx >= 0 {
				sshUser = sshAuth[:idx]
				if sshPass == "" {
					sshPass = sshAuth[idx+1:]
				}
			}
			sshKey := qval(q, "privateKey", "")
			if sshUser == "" || (sshPass == "" && sshKey == "") {
				return model.Profile{}, errors.New("BAD_SSH_AUTH")
			}
			sshSet := map[string]any{
				"address":  host,
				"port":     port,
				"user":     sshUser,
				"password": sshPass,
			}
			if sshKey != "" {
				sshSet["privateKey"] = sshKey
			}
			if ph := qval(q, "passphrase", ""); ph != "" {
				sshSet["passphrase"] = ph
			}
			if sni := qval(q, "sni", ""); sni != "" {
				sshSet["sni"] = sni
			}
			if ug := qval(q, "udpgwPort", ""); ug != "" && ug != "0" {
				n, err := parsePort(ug)
				if err != nil {
					return model.Profile{}, err
				}
				sshSet["udpgwPort"] = n
			}
			ob = map[string]any{"protocol": "ssh", "tag": "proxy", "settings": sshSet}
		default:
			return model.Profile{}, errors.New("UNSUPPORTED_PROTOCOL")
		}

		if protocol != "ssh" {
			ss, err := buildStream(q)
			if err != nil {
				return model.Profile{}, err
			}
			ob["streamSettings"] = ss
		}
		outs = []map[string]any{ob}
	}

	if name == "" {
		name = strings.ToUpper(protocol)
	}
	if len(name) > 160 {
		name = name[:160]
	}
	outs[0]["tag"] = "proxy"
	rawOut, err := json.Marshal(outs)
	if err != nil {
		return model.Profile{}, err
	}
	return model.Profile{
		ID:        newID(),
		Group:     group,
		Name:      name,
		Host:      host,
		Port:      port,
		Protocol:  protocol,
		Outbounds: string(rawOut),
	}, nil
}

func buildStream(q map[string]string) (map[string]any, error) {
	netType := strings.ToLower(qval(q, "type", "tcp"))
	sec := strings.ToLower(qval(q, "security", "none"))
	if netType == "raw" {
		netType = "tcp"
	}
	if netType == "splithttp" {
		netType = "xhttp"
	}
	if sec == "xtls" {
		sec = "tls"
	}
	o := map[string]any{"network": netType, "security": sec}
	switch netType {
	case "tcp":
		if q["headerType"] == "http" {
			o["tcpSettings"] = map[string]any{
				"header": map[string]any{
					"type": "http",
					"request": map[string]any{
						"path":    []string{qval(q, "path", "/")},
						"headers": map[string]any{"Host": []string{qval(q, "host", "")}},
					},
				},
			}
		}
	case "ws":
		o["wsSettings"] = map[string]any{
			"path":    qval(q, "path", "/"),
			"headers": map[string]any{"Host": qval(q, "host", "")},
		}
	case "grpc":
		o["grpcSettings"] = map[string]any{
			"serviceName": qval(q, "serviceName", qval(q, "path", "")),
			"multiMode":   q["mode"] == "multi",
			"authority":   qval(q, "authority", ""),
		}
	case "httpupgrade":
		o["httpupgradeSettings"] = map[string]any{
			"path": qval(q, "path", "/"),
			"host": qval(q, "host", ""),
		}
	case "xhttp":
		x := map[string]any{
			"path": qval(q, "path", "/"),
			"host": qval(q, "host", ""),
			"mode": qval(q, "mode", "auto"),
		}
		if extra := qval(q, "extra", ""); extra != "" {
			var em map[string]any
			if err := json.Unmarshal([]byte(extra), &em); err == nil {
				x["extra"] = em
			}
		}
		o["xhttpSettings"] = x
	case "h2", "http":
		var hosts []string
		if h := qval(q, "host", ""); h != "" {
			for _, part := range strings.Split(h, ",") {
				if t := strings.TrimSpace(part); t != "" {
					hosts = append(hosts, t)
				}
			}
		}
		o["httpSettings"] = map[string]any{
			"path": qval(q, "path", "/"),
			"host": hosts,
		}
	case "kcp":
		o["kcpSettings"] = map[string]any{
			"seed":   qval(q, "seed", ""),
			"header": map[string]any{"type": qval(q, "headerType", "none")},
		}
	default:
		return nil, errors.New("UNSUPPORTED_TRANSPORT")
	}

	if sec == "tls" {
		tls := map[string]any{
			"serverName": qval(q, "sni", qval(q, "serverName", "")),
		}
		if fp := qval(q, "fp", ""); fp != "" {
			tls["fingerprint"] = fp
		}
		if alpnRaw := qval(q, "alpn", ""); alpnRaw != "" {
			var alpn []string
			for _, part := range strings.Split(alpnRaw, ",") {
				if t := strings.TrimSpace(part); t != "" {
					alpn = append(alpn, t)
				}
			}
			if len(alpn) > 0 {
				tls["alpn"] = alpn
			}
		}
		vcn := qval(q, "vcn", qval(q, "verifyPeerCertByName", ""))
		if vcn != "" {
			tls["verifyPeerCertByName"] = vcn
		}
		pcs := qval(q, "pcs", qval(q, "pinnedPeerCertSha256", ""))
		if pcs != "" {
			tls["pinnedPeerCertSha256"] = pcs
		}
		if ech := qval(q, "ech", qval(q, "echConfigList", "")); ech != "" {
			tls["echConfigList"] = ech
		}
		if (isTruthy(q["allowInsecure"]) || isTruthy(q["insecure"])) && vcn == "" && pcs == "" {
			tls["allowInsecure"] = true
		}
		o["tlsSettings"] = tls
	} else if sec == "reality" {
		pbk := qval(q, "pbk", "")
		if pbk == "" {
			return nil, errors.New("REALITY_KEY_MISSING")
		}
		r := map[string]any{
			"serverName":  qval(q, "sni", ""),
			"fingerprint": qval(q, "fp", "chrome"),
			"publicKey":   pbk,
			"shortId":     qval(q, "sid", ""),
			"spiderX":     qval(q, "spx", "/"),
		}
		if pqv := qval(q, "pqv", qval(q, "mldsa65Verify", "")); pqv != "" {
			r["mldsa65Verify"] = pqv
		}
		o["realitySettings"] = r
	} else if sec != "none" && sec != "" {
		return nil, errors.New("UNSUPPORTED_SECURITY")
	}
	return o, nil
}
