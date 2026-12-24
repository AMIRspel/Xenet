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
func RouteInterface(dns string) net.Interface {
	ip := net.ParseIP(dns)
	if ip == nil {
		return net.Interface{}
	}
	c, err := net.DialUDP("udp", nil, &net.UDPAddr{IP: ip, Port: 53})
	if err != nil {
		return net.Interface{}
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
				return iface
			}
		}
	}
	return net.Interface{}
}

func routeMTU(dns string) int { return RouteInterface(dns).MTU }
