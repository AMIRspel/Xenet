package model

import (
	"encoding/json"
	"errors"
	"strings"
)

// SSHOutbounds keeps private keys, passphrases and other fields absent from
// the desktop editor. Reject an unreadable original instead of replacing it.
func SSHOutbounds(in SSHInput, previous string) (string, error) {
	out := []map[string]any{{"protocol": "ssh", "tag": "proxy", "settings": map[string]any{}}}
	if in.ID != "" {
		if json.Unmarshal([]byte(previous), &out) != nil || len(out) == 0 || out[0]["protocol"] != "ssh" {
			return "", errors.New("BAD_SSH_AUTH")
		}
	}
	settings, ok := out[0]["settings"].(map[string]any)
	if !ok {
		return "", errors.New("BAD_SSH_AUTH")
	}
	key, _ := settings["privateKey"].(string)
	if in.Password == "" && key == "" {
		return "", errors.New("BAD_SSH_AUTH")
	}
	if in.UDPGWPort < 0 || in.UDPGWPort > 65535 {
		return "", errors.New("BAD_PORT")
	}
	if in.UDPGWPort == 0 {
		delete(settings, "udpgwPort")
	} else {
		settings["udpgwPort"] = in.UDPGWPort
	}
	settings["address"] = in.Host
	settings["port"] = in.Port
	settings["user"] = in.User
	settings["password"] = in.Password
	if sni := strings.TrimSpace(in.SNI); sni != "" {
		settings["sni"] = sni
	} else {
		delete(settings, "sni")
	}
	raw, err := json.Marshal(out)
	return string(raw), err
}
