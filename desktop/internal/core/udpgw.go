package core

import (
	"bytes"
	"encoding/binary"
	"io"
	"net"
	"time"
)

// A SOCKS association owns a single SSH direct-tcpip channel to BadVPN.
// The gateway sees numeric destinations only. Never resolve a name locally.
const maxGatewayFrame = 65507

func gatewayPacket(packet []byte, routes map[string]uint16) []byte {
	if len(packet) < 4 || packet[0] != 0 || packet[1] != 0 || packet[2] != 0 {
		return nil
	}
	flags, header := byte(0), 10
	switch packet[3] {
	case 1:
	case 4:
		flags = 8
		header = 22
	default:
		return nil
	}
	if len(packet) <= header || len(packet)-1 > maxGatewayFrame {
		return nil
	}
	key := string(packet[4:header])
	id, ok := routes[key]
	if !ok {
		if len(routes) >= 256 {
			return nil
		}
		id = uint16(len(routes))
		routes[key] = id
		flags |= 2 // rebind on first datagram for this destination
	}
	frame := make([]byte, len(packet)+1)
	binary.LittleEndian.PutUint16(frame, uint16(len(packet)-1))
	frame[2] = flags
	binary.LittleEndian.PutUint16(frame[3:], id)
	copy(frame[5:], packet[4:])
	return frame
}

func readGateway(stream io.Reader, udp *net.UDPConn, peer *net.UDPAddr) {
	defer udp.Close()
	var size [2]byte
	for {
		if _, err := io.ReadFull(stream, size[:]); err != nil {
			return
		}
		n := int(binary.LittleEndian.Uint16(size[:]))
		if n < 3 || n > maxGatewayFrame {
			return
		}
		packet := make([]byte, n+1)
		if _, err := io.ReadFull(stream, packet[1:]); err != nil {
			return
		}
		if packet[1]&1 != 0 {
			continue
		}
		atyp, header := byte(1), 10
		if packet[1]&8 != 0 {
			atyp = 4
			header = 22
		}
		if len(packet) <= header {
			return
		}
		copy(packet, []byte{0, 0, 0, atyp})
		if _, err := udp.WriteToUDP(packet, peer); err != nil {
			return
		}
	}
}

func serveGateway(control net.Conn, stream net.Conn) {
	defer stream.Close()
	udp, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		return
	}
	defer udp.Close()
	_ = udp.SetReadBuffer(262144)
	_ = udp.SetWriteBuffer(262144)
	port := udp.LocalAddr().(*net.UDPAddr).Port
	if _, err = control.Write([]byte{5, 0, 0, 1, 127, 0, 0, 1, byte(port >> 8), byte(port)}); err != nil {
		return
	}
	control.SetDeadline(time.Time{})
	go func() { var b [1]byte; control.Read(b[:]); udp.Close(); stream.Close() }()
	buf := make([]byte, 65535)
	routes := make(map[string]uint16)
	var peer *net.UDPAddr
	for {
		n, addr, err := udp.ReadFromUDP(buf)
		if err != nil {
			return
		}
		if !addr.IP.IsLoopback() || (peer != nil && (peer.Port != addr.Port || !peer.IP.Equal(addr.IP))) {
			continue
		}
		frame := gatewayPacket(buf[:n], routes)
		if frame == nil {
			continue
		}
		if peer == nil {
			peer = addr
			go readGateway(stream, udp, peer)
		}
		if _, err := io.Copy(stream, bytes.NewReader(frame)); err != nil {
			return
		}
	}
}
