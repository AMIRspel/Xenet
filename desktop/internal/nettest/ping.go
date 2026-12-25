package nettest

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"

	"app.xenet.desktop/internal/core"
	"app.xenet.desktop/internal/model"
)

const (
	pingPrimary  = "https://www.gstatic.com/generate_204"
	pingFallback = "https://cp.cloudflare.com/generate_204"
	pingAndroid  = "https://connectivitycheck.android.com/generate_204"
	realFallback = "https://cachefly.cachefly.net/10mb.test"
)

func resolvePingURL(key string) (string, string) {
	switch key {
	case "cloudflare":
		return pingFallback, pingPrimary
	case "android":
		return pingAndroid, pingFallback
	default:
		return pingPrimary, pingFallback
	}
}

func proxyClient(httpPort int, timeout time.Duration) *http.Client {
	pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", httpPort))
	return &http.Client{
		Transport: &http.Transport{
			Proxy:               http.ProxyURL(pu),
			DisableCompression:  true,
			MaxIdleConnsPerHost: 2,
		},
		Timeout: timeout,
	}
}

func probeOnce(ctx context.Context, client *http.Client, endpoint string) (int64, error) {
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, endpoint, nil)
	if err != nil {
		return -1, err
	}
	req.Header.Set("Cache-Control", "no-store")
	req.Header.Set("User-Agent", "Xenet/1.3")
	start := time.Now()
	resp, err := client.Do(req)
	if err != nil {
		return -1, err
	}
	_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
	_ = resp.Body.Close()
	if resp.StatusCode != 204 && resp.StatusCode != 200 {
		return -1, fmt.Errorf("HTTP_%d", resp.StatusCode)
	}
	ms := time.Since(start).Milliseconds()
	if ms < 1 {
		ms = 1
	}
	return ms, nil
}

// PingProfile starts an isolated Xray/SSH instance and measures real HTTP proxy latency.
func PingProfile(ctx context.Context, p model.Profile, opts model.ConnectionOptions) model.TestResult {
	now := time.Now().UnixMilli()
	inst, err := core.Start(p, opts, false, false)
	if err != nil {
		return model.TestResult{ID: p.ID, Kind: "ping", Ping: -1, Mbps: -1, Error: err.Error(), TestedAt: now}
	}
	defer inst.Stop()

	to := time.Duration(opts.PingTimeout) * time.Millisecond
	if to < 2*time.Second {
		to = 3 * time.Second
	}
	client := proxyClient(inst.HTTPPort, to)
	defer client.CloseIdleConnections()
	p1, p2 := resolvePingURL(opts.PingURL)
	ms, err := probeOnce(ctx, client, p1)
	if err != nil {
		ms, err = probeOnce(ctx, client, p2)
	}
	if err != nil {
		return model.TestResult{ID: p.ID, Kind: "ping", Ping: -1, Mbps: -1, Error: "TIMEOUT", TestedAt: time.Now().UnixMilli()}
	}
	// Warm keep-alive RTT sample when possible
	if warm, err2 := probeOnce(ctx, client, p1); err2 == nil && warm > 0 {
		ms = warm
	}
	return model.TestResult{ID: p.ID, Kind: "ping", Ping: ms, Mbps: -1, TestedAt: time.Now().UnixMilli()}
}

// RealTestProfile measures real proxy latency followed by up to 2 MiB / 4s download speed.
func RealTestProfile(ctx context.Context, p model.Profile, opts model.ConnectionOptions) model.TestResult {
	now := time.Now().UnixMilli()
	inst, err := core.Start(p, opts, false, true)
	if err != nil {
		return model.TestResult{ID: p.ID, Kind: "real", Ping: -1, Mbps: -1, Error: err.Error(), TestedAt: now}
	}
	defer inst.Stop()

	to := time.Duration(opts.PingTimeout) * time.Millisecond
	if to < 4*time.Second {
		to = 4 * time.Second
	}
	pClient := proxyClient(inst.HTTPPort, to)
	defer pClient.CloseIdleConnections()
	primary, alternate := resolvePingURL(opts.PingURL)
	pingMs, err := probeOnce(ctx, pClient, primary)
	if err != nil {
		pingMs, err = probeOnce(ctx, pClient, alternate)
	}
	dlBytes, mbps, firstByte, dlErr := sampleDownload(ctx, inst.HTTPPort, fmt.Sprintf("https://speed.cloudflare.com/__down?bytes=2097152&xenet=%d", time.Now().UnixNano()), 2*1024*1024, 4*time.Second)
	if dlErr != nil {
		dlBytes, mbps, firstByte, dlErr = sampleDownload(ctx, inst.HTTPPort, realFallback, 2*1024*1024, 4*time.Second)
	}
	if pingMs < 0 && dlErr == nil {
		pingMs = firstByte
	}
	errCode := ""
	if dlErr != nil {
		errCode = "SHORT_SAMPLE"
		if pingMs < 0 {
			errCode = "TIMEOUT"
		}
	}
	result := model.TestResult{
		ID:       p.ID,
		Kind:     "real",
		Ping:     pingMs,
		Bytes:    dlBytes,
		Mbps:     mbps,
		Error:    errCode,
		TestedAt: time.Now().UnixMilli(),
	}

	return result
}

func sampleDownload(ctx context.Context, httpPort int, endpoint string, maxBytes int64, maxDur time.Duration) (int64, float64, int64, error) {
	dlCtx, cancel := context.WithTimeout(ctx, maxDur+4*time.Second)
	defer cancel()
	client := proxyClient(httpPort, maxDur+4*time.Second)
	defer client.CloseIdleConnections()
	started := time.Now()
	req, err := http.NewRequestWithContext(dlCtx, http.MethodGet, endpoint, nil)
	if err != nil {
		return 0, -1, -1, err
	}
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("Cache-Control", "no-store")
	resp, err := client.Do(req)
	if err != nil {
		return 0, -1, -1, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return 0, -1, -1, fmt.Errorf("HTTP_%d", resp.StatusCode)
	}

	if !strings.HasPrefix(strings.ToLower(resp.Header.Get("Content-Type")), "application/octet-stream") && !strings.HasPrefix(strings.ToLower(resp.Header.Get("Content-Type")), "binary/octet-stream") && !strings.HasPrefix(strings.ToLower(resp.Header.Get("Content-Type")), "application/x-binary") {
		return 0, -1, -1, fmt.Errorf("RESPONSE")
	}
	bodyStart := time.Now()
	cutoff := time.AfterFunc(maxDur, cancel)
	defer cutoff.Stop()
	firstByte := max(int64(1), bodyStart.Sub(started).Milliseconds())
	deadline := bodyStart.Add(maxDur)
	buf := make([]byte, 32*1024)
	var total int64
	for total < maxBytes && time.Now().Before(deadline) {
		if ctx.Err() != nil {
			break
		}
		n, rerr := resp.Body.Read(buf[:min(int64(len(buf)), maxBytes-total)])
		if n > 0 {
			total += int64(n)
		}
		if rerr != nil {
			break
		}
	}
	elapsed := time.Since(bodyStart).Seconds()
	if total < 16384 || elapsed <= 0 {
		return total, -1, -1, fmt.Errorf("SHORT_SAMPLE")
	}
	mbps := (float64(total) * 8.0) / (elapsed * 1_000_000.0)
	return total, mbps, firstByte, nil
}

// PickBest returns the fastest working profile from target based on real speed + latency.
func PickBest(target []model.Profile, results map[string]model.TestResult) *model.Profile {
	var best *model.Profile
	var high float64
	for i, p := range target {
		r, ok := results[p.ID]
		if !ok || r.Ping < 0 || (r.Error != "" && r.Error != "SHORT_SAMPLE") {
			continue
		}
		score := -float64(max(1, r.Ping))
		if r.Mbps > 0 {
			score = r.Mbps / (1 + float64(max(1, r.Ping))/250)
		}
		if best == nil || score > high {
			best = &target[i]
			high = score
		}
	}
	return best
}

// Healthy uses fresh HTTPS connections through the local proxy only.
// Never persist the results or count an HTTP redirect as connectivity.
func Healthy(ctx context.Context, port int, key string) bool {
	client := proxyClient(port, 4*time.Second)
	defer client.CloseIdleConnections()
	client.CheckRedirect = func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }
	a, b := resolvePingURL(key)
	for _, endpoint := range []string{a, b} {
		req, err := http.NewRequestWithContext(ctx, "GET", endpoint, nil)
		if err != nil {
			continue
		}
		res, err := client.Do(req)
		if err == nil {
			res.Body.Close()
			if res.StatusCode == 204 || res.StatusCode == 200 {
				return true
			}
		}
	}
	return false
}
