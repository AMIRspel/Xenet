package nettest

import (
	"context"
	"crypto/rand"
	"encoding/binary"
	"io"
	"math"
	"net"
	"time"

	"app.xenet.desktop/internal/model"
)

func qualityScore(r model.TestResult) float64 {
	loss := r.Loss
	if r.Samples == 0 {
		loss = 50
	}
	return 3*min(30, max(0, r.Mbps)) - float64(max(1, r.Ping)) - 2*float64(max(0, r.Jitter)) - 4*float64(loss)
}
func summarize(r *model.TestResult, times []int64) {
	if len(times) == 0 {
		return
	}
	prev, sum, ok := int64(-1), int64(0), 0
	for _, ms := range times {
		if ms < 0 {
			continue
		}
		if prev >= 0 {
			sum += int64(math.Abs(float64(ms - prev)))
		}
		prev = ms
		ok++
	}
	r.Samples = len(times)
	r.Loss = 100 * (len(times) - ok) / len(times)
	r.Jitter = -1
	if ok >= 2 {
		r.Jitter = int(sum / int64(ok-1))
	}
}

// Probe DNS over the local Xray relay. Never fall back to a direct query.
func probeQuality(ctx context.Context, r *model.TestResult, port int, dns string) {
	ip := net.ParseIP(dns).To4()
	if ip == nil {
		return
	}
	local := net.IPv4(127, 0, 0, 1)
	control, err := net.DialTimeout("tcp", (&net.TCPAddr{IP: local, Port: port}).String(), 800*time.Millisecond)
	if err != nil {
		return
	}
	defer control.Close()
	control.SetDeadline(time.Now().Add(1500 * time.Millisecond))
	var reply [10]byte
	if _, err = control.Write([]byte{5, 1, 0}); err != nil {
		return
	}
	if _, err = io.ReadFull(control, reply[:2]); err != nil || reply[0] != 5 || reply[1] != 0 {
		return
	}
	if _, err = control.Write([]byte{5, 3, 0, 1, 0, 0, 0, 0, 0, 0}); err != nil {
		return
	}
	if _, err = io.ReadFull(control, reply[:]); err != nil || binary.BigEndian.Uint32(reply[:4]) != 0x05000001 {
		return
	}
	relay := int(binary.BigEndian.Uint16(reply[8:]))
	if relay == 0 {
		return
	}
	conn, err := net.DialUDP("udp4", nil, &net.UDPAddr{IP: local, Port: relay})
	if err != nil {
		return
	}
	defer conn.Close()
	q := []byte{0, 0, 0, 1, 0, 0, 0, 0, 0, 53, 0, 0, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0, 0, 1, 0, 1}
	copy(q[4:8], ip)
	if _, err = rand.Read(q[10:12]); err != nil {
		return
	}
	var times []int64
	end := time.Now().Add(2400 * time.Millisecond)
	for i := 0; i < 5 && ctx.Err() == nil && time.Now().Before(end); i++ {
		q[11]++
		start := time.Now()
		deadline := start.Add(700 * time.Millisecond)
		if deadline.After(end) {
			deadline = end
		}
		conn.SetDeadline(deadline)
		if _, err = conn.Write(q); err != nil {
			return
		}
		ms := int64(-1)
		var b [512]byte
		for {
			n, err := conn.Read(b[:])
			if err != nil {
				break
			}
			if n >= 22 && b[3] == 1 && b[9] == 53 && b[10] == q[10] && b[11] == q[11] && b[12]&128 != 0 {
				ms = time.Since(start).Milliseconds()
				break
			}
		}
		times = append(times, ms)
	}
	summarize(r, times)
}
