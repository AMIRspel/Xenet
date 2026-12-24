package model

import (
	"crypto/sha256"
	"fmt"
	"time"
)

const HistoryWindow = 7 * 24 * time.Hour
const MaxHistory = 1200

// Only opaque keys and connection statistics are retained, never profile credentials or network names.
type Observation struct {
	At      int64   `json:"at"`
	Network string  `json:"network"`
	Server  string  `json:"server"`
	Event   string  `json:"event"`
	Seconds int64   `json:"seconds,omitempty"`
	Ping    int64   `json:"ping,omitempty"`
	Mbps    float64 `json:"mbps,omitempty"`
	Loss    int     `json:"loss,omitempty"`
	Jitter  int     `json:"jitter,omitempty"`
}

func Fingerprint(s string) string { return fmt.Sprintf("%.16x", sha256.Sum256([]byte(s))) }
func ServerKey(p Profile) string  { return Fingerprint(p.Group + "\x00" + p.Outbounds) }
func (d *StoreData) PruneHistory(now int64) {
	if len(d.History) == 0 {
		return
	}
	active := map[string]bool{}
	for _, p := range d.Profiles {
		active[ServerKey(p)] = true
	}
	kept := d.History[:0]
	for _, o := range d.History {
		if o.At <= now && now-o.At < HistoryWindow.Milliseconds() && active[o.Server] {
			kept = append(kept, o)
		}
	}
	if len(kept) > MaxHistory {
		kept = kept[len(kept)-MaxHistory:]
	}
	d.History = kept
}
