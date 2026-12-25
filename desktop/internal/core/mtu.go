package core

import "net"

func adaptiveMTU(link int, ssh bool) int {
	if link <= 0 {
		return 1360
	}
	reserve := 100
	if ssh {
		reserve = 120
	}
	return max(1280, min(1400, link-reserve))
}

// UDP connect selects a route locally. No packet is sent to the resolver.
func routeMTU(dns string) int {
	ip := net.ParseIP(dns)
	if ip == nil {
		return 0
	}
	c, err := net.DialUDP("udp", nil, &net.UDPAddr{IP: ip, Port: 53})
	if err != nil {
		return 0
	}
	defer c.Close()
	local := c.LocalAddr().(*net.UDPAddr).IP
	all, _ := net.Interfaces()
	for _, iface := range all {
		if iface.Flags&net.FlagLoopback != 0 {
			continue
		}
		addresses, _ := iface.Addrs()
		for _, addr := range addresses {
			if n, ok := addr.(*net.IPNet); ok && n.IP.Equal(local) {
				return iface.MTU
			}
		}
	}
	return 0
}

// Prefer the actual server route when the address is numeric. Never resolve a
// profile hostname outside the tunnel for an MTU estimate.
func serverMTU(host, resolver string) int {
	if ip := net.ParseIP(host); ip != nil && !ip.IsLoopback() {
		if mtu := routeMTU(host); mtu > 0 {
			return mtu
		}
	}
	return routeMTU(resolver)
}
