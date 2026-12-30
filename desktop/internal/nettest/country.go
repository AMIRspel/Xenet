package nettest

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"time"
)

// Country returns only the network's ISO country code. Port zero is used
// before tunnel setup. An exit probe must always use the local proxy.
func Country(ctx context.Context, port int) string {
	timeout := 5 * time.Second
	client := proxyClient(port, timeout)
	if port == 0 {
		client.Transport = &http.Transport{}
		client.Timeout = 1500 * time.Millisecond
	}
	defer client.CloseIdleConnections()
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://speed.cloudflare.com/meta", nil)
	if err != nil {
		return ""
	}
	resp, err := client.Do(req)
	if err != nil {
		return ""
	}
	defer resp.Body.Close()
	var meta struct {
		Country string `json:"country"`
	}
	if resp.StatusCode != http.StatusOK || json.NewDecoder(io.LimitReader(resp.Body, 16384)).Decode(&meta) != nil {
		return ""
	}
	code := meta.Country
	if len(code) != 2 || code[0] < 'A' || code[0] > 'Z' || code[1] < 'A' || code[1] > 'Z' {
		return ""
	}
	return code
}
