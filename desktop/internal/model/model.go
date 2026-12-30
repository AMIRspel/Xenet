package model

// Profile represents a single proxy/VPN server configuration.
type Profile struct {
	ID        string `json:"id"`
	Group     string `json:"group"`
	Name      string `json:"name"`
	Host      string `json:"host"`
	Port      int    `json:"port"`
	Protocol  string `json:"protocol"`
	Outbounds string `json:"outbounds"` // JSON array string of Xray outbound(s) or SSH config
}

// Group represents a subscription group.
type Group struct {
	ID       string `json:"id"`
	Name     string `json:"name"`
	URL      string `json:"url"`
	Updated  int64  `json:"updated"`
	Upload   int64  `json:"upload,omitempty"`
	Download int64  `json:"download,omitempty"`
	Total    int64  `json:"total,omitempty"`
	Expire   int64  `json:"expire,omitempty"`
}

// TestResult holds persisted ping/speed test results for a profile.
type TestResult struct {
	Loaded   int64   `json:"loaded,omitempty"` // HTTPS latency during the sample, in ms.
	Samples  int     `json:"samples,omitempty"`
	Jitter   int     `json:"jitter"`
	Loss     int     `json:"loss"`
	ID       string  `json:"id"`
	Kind     string  `json:"kind"` // "ping" or "real"
	Ping     int64   `json:"ping"` // ms, -1 if failed
	Bytes    int64   `json:"bytes"`
	Mbps     float64 `json:"mbps"` // -1 if not measured
	Error    string  `json:"error"`
	TestedAt int64   `json:"testedAt"`
}

// ConnectionOptions holds user connection & behavior preferences.
type ConnectionOptions struct {
	Mode               string `json:"mode"` // "proxy" or "tun"
	DNS                string `json:"dns"`  // "1.1.1.1", "8.8.8.8", "9.9.9.9", "94.140.14.14", "77.88.8.8"
	MTUMode            string `json:"mtuMode"`
	MTU                int    `json:"mtu"`                // 1280..1500
	Mux                string `json:"mux"`                // "config", "off", "on"
	Concurrency        int    `json:"concurrency"`        // 1..16
	Fragment           string `json:"fragment"`           // "config", "tlshello"
	FragmentSize       string `json:"fragmentSize"`       // "50-100", "100-200", "200-400"
	FragmentDelay      string `json:"fragmentDelay"`      // "0-1", "1-3", "10-20"
	KeepAlive          string `json:"keepAlive"`          // "config", "on"
	TCPFastOpen        bool   `json:"tcpFastOpen"`        // TCP Fast Open
	BypassLan          bool   `json:"bypassLan"`          // Bypass LAN / Private IPs
	BypassIran         bool   `json:"bypassIran"`         // Bypass Iran (.ir) sites
	Sniffing           bool   `json:"sniffing"`           // HTTP/TLS/QUIC protocol sniffing
	DomainStrategy     string `json:"domainStrategy"`     // "AsIs", "IPIfNonMatch", "IPOnDemand"
	PingTimeout        int    `json:"pingTimeout"`        // 2000, 4000, 6000
	PingURL            string `json:"pingUrl"`            // "gstatic", "cloudflare", "android"
	SubAutoUpdateHours int    `json:"subAutoUpdateHours"` // 0, 1, 3, 6, 8, 12, 24
	Theme              string `json:"theme"`              // "system", "light", "dark"
}

// DefaultOptions returns safe defaults matching Android Xenet.
func DefaultOptions() ConnectionOptions {
	return ConnectionOptions{
		Mode:               "proxy",
		DNS:                "1.1.1.1",
		MTU:                1400,
		Mux:                "config",
		Concurrency:        4,
		Fragment:           "config",
		FragmentSize:       "100-200",
		FragmentDelay:      "10-20",
		KeepAlive:          "config",
		TCPFastOpen:        false,
		BypassLan:          true,
		BypassIran:         false,
		Sniffing:           true,
		DomainStrategy:     "AsIs",
		PingTimeout:        3000,
		PingURL:            "gstatic",
		SubAutoUpdateHours: 8,
		Theme:              "system",
	}
}

// SmartHistory is a network and mode specific scheduling hint.
type SmartHistory struct {
	Score float64 `json:"score"`
	At    int64   `json:"at"`
}

// StoreData is the persisted JSON root document.
type StoreData struct {
	SmartHistory map[string]SmartHistory `json:"smartHistory,omitempty"`
	Profiles     []Profile               `json:"profiles"`
	Groups       []Group                 `json:"groups"`
	Selected     string                  `json:"selected"`
	Results      map[string]TestResult   `json:"results"`
	Options      ConnectionOptions       `json:"options"`
}

// TunStatus describes whether the OS has granted TUN mode privileges.
type TunStatus struct {
	Ready      bool   `json:"ready"`
	Platform   string `json:"platform"`   // "windows" or "linux"
	Detail     string `json:"detail"`     // human-readable explanation
	CanRequest bool   `json:"canRequest"` // true if GUI elevation prompt is supported
}

// AppSnapshot is pushed to the frontend whenever state changes.
type AppSnapshot struct {
	State           string    `json:"state"` // "idle", "starting", "connected", "testing", "stopping"
	Kind            string    `json:"kind"`  // "vpn", "ping", "real", "smart"
	Mode            string    `json:"mode"`  // "proxy", "tun"
	ActiveID        string    `json:"activeId"`
	SourceCountry   string    `json:"sourceCountry"`
	ExitCountry     string    `json:"exitCountry"`
	ActiveName      string    `json:"activeName"`
	Done            int       `json:"done"`
	Total           int       `json:"total"`
	Error           string    `json:"error"`
	HTTPPort        int       `json:"httpPort"`
	SocksPort       int       `json:"socksPort"`
	ConnectedAt     int64     `json:"connectedAt"`
	Tun             TunStatus `json:"tun"`
	Data            StoreData `json:"data"`
	UpdatingGroupID string    `json:"updatingGroupId"`
}

// SpeedProbe holds a single direct or VPN Cloudflare speed test result.
type SpeedProbe struct {
	ViaVPN       bool    `json:"viaVpn"`
	OK           bool    `json:"ok"`
	PingMs       int64   `json:"pingMs"`
	JitterMs     int64   `json:"jitterMs"`
	DownloadMbps float64 `json:"downloadMbps"`
	UploadMbps   float64 `json:"uploadMbps"`
	IP           string  `json:"ip"`
	ISP          string  `json:"isp"`
	Country      string  `json:"country"`
	Colo         string  `json:"colo"`
	Error        string  `json:"error"`
}

// SpeedReport compares Direct vs VPN (or single direct test).
type SpeedReport struct {
	ServerName string      `json:"serverName"`
	Direct     *SpeedProbe `json:"direct,omitempty"`
	VPN        *SpeedProbe `json:"vpn,omitempty"`
	Verdict    string      `json:"verdict"`
	TestedAt   int64       `json:"testedAt"`
}

// SSHInput is used by the Add/Edit SSH dialog.
type SSHInput struct {
	UDPGWPort int    `json:"udpgwPort"`
	ID        string `json:"id"`
	Name      string `json:"name"`
	Host      string `json:"host"`
	Port      int    `json:"port"`
	User      string `json:"user"`
	Password  string `json:"password"`
	SNI       string `json:"sni"`
}
