//go:build !windows

package main

import (
	"context"
	"net"
	"os/exec"
	"strings"
	"time"
)

func networkIdentity(iface net.Interface) string {
	ctx, cancel := context.WithTimeout(context.Background(), 650*time.Millisecond)
	defer cancel()
	output, err := exec.CommandContext(ctx, "/usr/bin/nmcli", "-g", "GENERAL.CON-UUID", "device", "show", iface.Name).Output()
	uuid := strings.TrimSpace(string(output))
	if err == nil && len(uuid) == 36 {
		return uuid
	}
	return iface.Name
}
