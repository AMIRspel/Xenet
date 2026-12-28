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
	realFallback = "https://proof.ovh.net/files/10Mb.dat"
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
		CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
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
	n, readErr := io.Copy(io.Discard, io.LimitReader(resp.Body, 1))
	_ = resp.Body.Close()
	if resp.StatusCode != 204 && (resp.StatusCode != 200 || n != 0 || readErr != nil) {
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
		p1 = p2
		ms, err = probeOnce(ctx, client, p1)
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
	inst, err := core.Start(p, opts, false, true)
	if err != nil {
		return model.TestResult{ID: p.ID, Kind: "real", Ping: -1, Mbps: -1, Error: err.Error(), TestedAt: time.Now().UnixMilli()}
	}
	defer inst.Stop()
	to := max(4*time.Second, time.Duration(opts.PingTimeout)*time.Millisecond)
	limit, duration := int64(2<<20), 4*time.Second
	client := proxyClient(inst.HTTPPort, to)
	defer client.CloseIdleConnections()
	primary, alternate := resolvePingURL(opts.PingURL)
	pingMs, err := probeOnce(ctx, client, primary)
	if err != nil {
		primary = alternate
		pingMs, err = probeOnce(ctx, client, primary)
	}
	if err == nil {
		if warm, e := probeOnce(ctx, client, primary); e == nil {
			pingMs = warm
		}
	}
	url := downloadEndpoint(limit)
	return downloadResult(ctx, p.ID, inst.HTTPPort, pingMs, url, realFallback, limit, duration)
}

func downloadResult(ctx context.Context, id string, port int, pingMs int64, primary, alternate string, limit int64, duration time.Duration) model.TestResult {
	dlBytes, mbps, firstByte, dlErr := sampleDownload(ctx, port, primary, limit, duration)
	if dlErr != nil && ctx.Err() == nil {
		dlBytes, mbps, firstByte, dlErr = sampleDownload(ctx, port, alternate, limit, duration)
	}
	errCode := ""
	if dlErr != nil {
		dlBytes, mbps = 0, -1
		if pingMs < 0 {
			errCode = "TIMEOUT"
			if dlErr.Error() == "HTTP_403" {
				errCode = "HTTP_403"
			}
		}
	} else if pingMs < 0 {
		pingMs = firstByte
	}
	result := model.TestResult{
		ID:       id,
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
	return sampleWithLoad(ctx, httpPort, endpoint, maxBytes, maxDur, nil)
}

func sampleWithLoad(ctx context.Context, httpPort int, endpoint string, maxBytes int64, maxDur time.Duration, onBody func(context.Context)) (int64, float64, int64, error) {
	dlCtx, cancel := context.WithTimeout(ctx, maxDur+4*time.Second)
	defer cancel()
	client := proxyClient(httpPort, maxDur+4*time.Second)
	defer client.CloseIdleConnections()
	req, err := http.NewRequestWithContext(dlCtx, http.MethodGet, endpoint, nil)
	if err != nil {
		return 0, -1, -1, err
	}
	if endpoint == realFallback {
		req.Header.Set("Range", fmt.Sprintf("bytes=0-%d", maxBytes-1))
	}
	req.Header.Set("Accept-Encoding", "identity")
	req.Header.Set("Cache-Control", "no-store")
	started := time.Now()
	resp, err := client.Do(req)
	if err != nil {
		return 0, -1, -1, err
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 && resp.StatusCode != http.StatusPartialContent {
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
	if onBody != nil {
		onBody(dlCtx)
	}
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
			if rerr != io.EOF && time.Now().Before(deadline) {
				return total, -1, -1, rerr
			}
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
		if !ok || r.Ping < 0 || r.Error != "" {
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

// SmartProbe runs a cheap proxy check or a single, isolated finalist transfer.
func SmartProbe(ctx context.Context, p model.Profile, opts model.ConnectionOptions, full, speed bool, activePort int, gate chan struct{}) SmartSample {
	s := SmartSample{Profile: p, Result: model.TestResult{ID: p.ID, Kind: "ping", Ping: -1, Mbps: -1, Error: "TIMEOUT", TestedAt: time.Now().UnixMilli()}}
	if ctx.Err() != nil {
		return s
	}
	port := activePort
	if port == 0 {
		inst, err := core.Start(p, opts, false, full)
		if err != nil {
			s.Result.Error = err.Error()
			return s
		}
		defer inst.Stop()
		port = inst.HTTPPort
	}
	client := proxyClient(port, max(2*time.Second, time.Duration(opts.PingTimeout)*time.Millisecond))
	defer client.CloseIdleConnections()
	first, other := resolvePingURL(opts.PingURL)
	limit, dur := int64(512<<10), 1100*time.Millisecond
	if speed {
		limit, dur = 1536<<10, 2*time.Second
	}
	return smartEndpoints(ctx, p, port, client, []string{first, other}, []string{downloadEndpoint(limit), realFallback}, limit, dur, full, speed, gate)
}

func probeEndpoints(ctx context.Context, p model.Profile, port int, client *http.Client, probes, downloads []string, limit int64, dur time.Duration, full bool) SmartSample {
	r := model.TestResult{ID: p.ID, Kind: "ping", Ping: -1, Mbps: -1, Error: "TIMEOUT", TestedAt: time.Now().UnixMilli()}
	s := SmartSample{Profile: p}
	var endpoint string
	for _, url := range probes {
		if ctx.Err() != nil {
			break
		}
		if delay, err := probeOnce(ctx, client, url); err == nil {
			endpoint = url
			r.Ping = delay
			r.Error = ""
			if warm, e := probeOnce(ctx, client, url); e == nil {
				r.Ping = warm
			} else {
				s.Failures++
			}
			break
		}
		if ctx.Err() != nil {
			break
		}
	}
	if full {
		r.Kind = "real"
		for _, url := range downloads {
			if ctx.Err() != nil {
				break
			}
			var loaded chan int64
			var onBody func(context.Context)
			if endpoint != "" {
				loaded = make(chan int64, 1)
				onBody = func(body context.Context) {
					go func() {
						ms, err := probeOnce(body, client, endpoint)
						if err != nil {
							ms = -1
						}
						loaded <- ms
					}()
				}
			}
			count, rate, ttfb, err := sampleWithLoad(ctx, port, url, limit, dur, onBody)
			if err != nil {
				continue
			}
			r.Bytes = count
			r.Mbps = rate
			if r.Ping < 0 {
				r.Ping = ttfb
				r.Error = ""
			}
			select {
			case s.Loaded = <-loaded:
			default:
				s.Loaded = -1
			}
			break
		}
	}
	r.TestedAt = time.Now().UnixMilli()
	s.Result = r
	return s
}

func downloadEndpoint(limit int64) string {
	return fmt.Sprintf("https://speed.cloudflare.com/__down?bytes=%d&xenet=%d", limit, time.Now().UnixNano())
}

// VerifyTunnel rejects redirects and portals. A binary response can verify a tunnel even if both 204 hosts are filtered.
func VerifyTunnel(ctx context.Context, port int, key string) bool {
	ctx, cancel := context.WithTimeout(ctx, 6*time.Second)
	defer cancel()
	client := proxyClient(port, 1800*time.Millisecond)
	defer client.CloseIdleConnections()
	first, other := resolvePingURL(key)
	return verifyEndpoints(ctx, port, client, []string{first, other}, []string{downloadEndpoint(32768), realFallback})
}

func verifyEndpoints(ctx context.Context, port int, client *http.Client, probes, downloads []string) bool {
	for _, url := range probes {
		if _, err := probeOnce(ctx, client, url); err == nil {
			return true
		}
	}
	for _, url := range downloads {
		if ctx.Err() != nil {
			return false
		}
		if _, _, _, err := sampleDownload(ctx, port, url, 32768, time.Second); err == nil {
			return true
		}
	}
	return false
}

// The short speed screen lets a high-RTT path make the final on measured throughput.
// Latency probes overlap. Body transfers share a single slot, including retries.
func smartEndpoints(ctx context.Context, p model.Profile, port int, client *http.Client, probes, downloads []string, limit int64, dur time.Duration, full, speed bool, gate chan struct{}) SmartSample {
	s := probeEndpoints(ctx, p, port, client, probes, downloads, limit, dur, full)
	if full || (!speed && s.valid()) || ctx.Err() != nil {
		return s
	}
	select {
	case gate <- struct{}{}:
		defer func() { <-gate }()
	case <-ctx.Done():
		return s
	}
	for _, url := range downloads {
		if ctx.Err() != nil {
			break
		}
		quick, stop := context.WithTimeout(ctx, 1800*time.Millisecond)
		n, rate, ttfb, err := sampleDownload(quick, port, url, 128<<10, 350*time.Millisecond)
		stop()
		if err != nil {
			continue
		}
		s.Result.Bytes = n
		s.Result.Mbps = rate
		if !s.valid() {
			s.Result.Ping = ttfb
			s.Result.Error = ""
		}
		break
	}
	return s
}
