package core

import (
	"container/list"
	"encoding/binary"
	"io"
	"net"
	"net/netip"
	"time"
)

// A SOCKS association owns a single SSH direct-tcpip channel to BadVPN.
// The gateway sees numeric destinations only. Never resolve a name locally.
const maxGatewayFrame = 65507

type routeSlot struct {
	key netip.AddrPort
	id  uint16
}
type gatewayRoutes struct {
	byPeer map[netip.AddrPort]*list.Element
	recent list.List
}

func (r *gatewayRoutes) encode(packet, storage []byte) []byte {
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
	addr, ok := netip.AddrFromSlice(packet[4 : header-2])
	if !ok {
		return nil
	}
	key := netip.AddrPortFrom(addr, binary.BigEndian.Uint16(packet[header-2:header]))
	if r.byPeer == nil {
		r.byPeer = make(map[netip.AddrPort]*list.Element)
	}
	e := r.byPeer[key]
	if e == nil {
		id := uint16(len(r.byPeer))
		if len(r.byPeer) == 256 {
			old := r.recent.Back()
			slot := old.Value.(routeSlot)
			delete(r.byPeer, slot.key)
			r.recent.Remove(old)
			id = slot.id
		}
		e = r.recent.PushFront(routeSlot{key, id})
		r.byPeer[key] = e
		flags |= 2
	} else {
		r.recent.MoveToFront(e)
	}
	id := e.Value.(routeSlot).id
	frame := storage[:len(packet)+1]
	binary.LittleEndian.PutUint16(frame, uint16(len(packet)-1))
	frame[2] = flags
	binary.LittleEndian.PutUint16(frame[3:], id)
	copy(frame[5:], packet[4:])
	return frame
}

func readGateway(stream io.Reader, udp *net.UDPConn, peer *net.UDPAddr) {
	defer udp.Close()
	storage := make([]byte, 2048)
	var size [2]byte
	for {
		if _, err := io.ReadFull(stream, size[:]); err != nil {
			return
		}
		n := int(binary.LittleEndian.Uint16(size[:]))
		if n < 3 || n > maxGatewayFrame {
			return
		}
		if cap(storage) < n+1 {
			storage = make([]byte, n+1)
		}
		packet := storage[:n+1]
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

func serveGateway(control net.Conn, stream net.Conn, prioritize func()) {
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
	storage := make([]byte, 65536)
	buf := storage[1:]
	var routes gatewayRoutes
	var peerTimeout time.Time
	var peer *net.UDPAddr
	for {
		if peer != nil {
			_ = udp.SetReadDeadline(peerTimeout)
		}
		n, addr, err := udp.ReadFromUDP(buf)
		if e, ok := err.(net.Error); ok && e.Timeout() {
			if _, err = stream.Write([]byte{3, 0, 1, 0, 0}); err != nil {
				return
			}
			peerTimeout = time.Now().Add(20 * time.Second)
			continue
		}
		if err != nil {
			return
		}
		if !addr.IP.IsLoopback() || (peer != nil && (peer.Port != addr.Port || !peer.IP.Equal(addr.IP))) {
			continue
		}
		frame := routes.encode(buf[:n], storage)
		if frame == nil {
			continue
		}
		if peer == nil {
			peer = addr
			go readGateway(stream, udp, peer)
		}
		prioritize()
		peerTimeout = time.Now().Add(20 * time.Second)
		if written, err := stream.Write(frame); err != nil || written != len(frame) {
			return
		}
	}
}
