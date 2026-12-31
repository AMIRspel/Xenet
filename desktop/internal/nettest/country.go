package nettest

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"strings"
	"time"
)

// Country uses port zero for the origin before tunnel setup. All exit
// requests must use the same local proxy, including on a failed first probe.
func Country(ctx context.Context, port int) string {
	if port < 0 || port > 65535 {
		return ""
	}
	timeout := 24 * time.Second
	client := proxyClient(port, 8*time.Second)
	if port == 0 {
		client.Transport = &http.Transport{}
		client.Timeout = 8 * time.Second
	}
	ctx, cancel := context.WithTimeout(ctx, timeout)
	defer cancel()
	defer client.CloseIdleConnections()

	for _, endpoint := range []string{
		"https://ipinfo.io/country",
		"https://www.cloudflare.com/cdn-cgi/trace",
		"https://api.country.is/",
	} {
		if ctx.Err() != nil {
			break
		}
		req, err := http.NewRequestWithContext(ctx, http.MethodGet, endpoint, nil)
		if err != nil {
			return ""
		}
		req.Header.Set("Cache-Control", "no-store")
		resp, err := client.Do(req)
		if err != nil {
			continue
		}
		body, err := io.ReadAll(io.LimitReader(resp.Body, 16384))
		resp.Body.Close()
		if err == nil && resp.StatusCode == http.StatusOK {
			if code := parseCountry(body); code != "" {
				return code
			}
		}
	}
	return ""
}

func parseCountry(data []byte) string {
	var meta struct {
		Country string `json:"country"`
	}
	body := strings.TrimSpace(string(data))
	if len(body) == 2 {
		meta.Country = body
	}
	for _, line := range strings.Split(body, "\n") {
		if country, found := strings.CutPrefix(line, "loc="); found {
			meta.Country = country
			break
		}
	}
	if meta.Country == "" && json.Unmarshal(data, &meta) != nil {
		return ""
	}
	code := strings.ToUpper(strings.TrimSpace(meta.Country))
	if len(code) != 2 || code == "XX" || code == "ZZ" || code[0] < 'A' || code[0] > 'Z' || code[1] < 'A' || code[1] > 'Z' {
		return ""
	}
	return code
}
