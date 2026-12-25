package nettest

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"math"
	"net/http"
	"net/url"
	"sort"
	"time"

	"app.xenet.desktop/internal/model"
)

// RunCloudflareSpeedTest benchmarks direct internet and (if connected) VPN throughput, ping, jitter, and ISP/IP.
func RunCloudflareSpeedTest(ctx context.Context, vpnPort int, tunActive bool, serverName string) model.SpeedReport {
	report := model.SpeedReport{
		ServerName: serverName,
		TestedAt:   time.Now().UnixMilli(),
	}
	if vpnPort > 0 {
		v := runProbe(ctx, vpnPort, true)
		report.VPN = &v
	}
	if !tunActive {
		d := runProbe(ctx, 0, false)
		report.Direct = &d
	}

	if report.VPN != nil {
		if !report.VPN.OK {
			report.Verdict = "VPN server did not respond to Cloudflare speed test."
		} else if report.Direct != nil && report.Direct.OK {
			report.Verdict = fmt.Sprintf("VPN: %.1f Mbps down · %.1f Mbps up · %d ms | Direct: %.1f Mbps · %d ms",
				report.VPN.DownloadMbps, report.VPN.UploadMbps, report.VPN.PingMs,
				report.Direct.DownloadMbps, report.Direct.PingMs)
		} else if tunActive {
			report.Verdict = fmt.Sprintf("VPN (TUN Mode): %.1f Mbps down · %.1f Mbps up · %d ms",
				report.VPN.DownloadMbps, report.VPN.UploadMbps, report.VPN.PingMs)
		} else {
			report.Verdict = fmt.Sprintf("VPN connected: %.1f Mbps down · %.1f Mbps up · %d ms",
				report.VPN.DownloadMbps, report.VPN.UploadMbps, report.VPN.PingMs)
		}
	} else if report.Direct != nil && report.Direct.OK {
		report.Verdict = fmt.Sprintf("Direct Internet: %.1f Mbps down · %.1f Mbps up · %d ms",
			report.Direct.DownloadMbps, report.Direct.UploadMbps, report.Direct.PingMs)
	} else {
		report.Verdict = "Could not reach Cloudflare speed test. Check your internet connection."
	}
	return report
}

func runProbe(ctx context.Context, httpPort int, viaVPN bool) model.SpeedProbe {
	probe := model.SpeedProbe{ViaVPN: viaVPN, PingMs: -1, JitterMs: -1, DownloadMbps: -1, UploadMbps: -1}
	tr := &http.Transport{DisableCompression: true}
	if httpPort > 0 {
		pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", httpPort))
		tr.Proxy = http.ProxyURL(pu)
	}
	client := &http.Client{Transport: tr, Timeout: 12 * time.Second}

	// 1. 5-sample median ping + jitter
	var samples []int64
	for i := 0; i < 5; i++ {
		if ctx.Err() != nil {
			break
		}
		if ms, err := probeOnce(ctx, client, pingFallback); err == nil {
			samples = append(samples, ms)
		}
	}
	if len(samples) == 0 {
		probe.Error = "TIMEOUT"
		return probe
	}
	sort.Slice(samples, func(i, j int) bool { return samples[i] < samples[j] })
	probe.PingMs = samples[len(samples)/2]
	if len(samples) > 1 {
		var sumDiff float64
		for i := 1; i < len(samples); i++ {
			sumDiff += math.Abs(float64(samples[i] - samples[i-1]))
		}
		probe.JitterMs = int64(math.Round(sumDiff / float64(len(samples)-1)))
	} else {
		probe.JitterMs = 0
	}

	// 2. Meta (IP, ISP, Country, Colo)
	if req, err := http.NewRequestWithContext(ctx, http.MethodGet, "https://speed.cloudflare.com/meta", nil); err == nil {
		req.Header.Set("User-Agent", "Xenet/1.3")
		if resp, err := client.Do(req); err == nil {
			b, _ := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
			_ = resp.Body.Close()
			var meta struct {
				ClientIP       string `json:"clientIp"`
				ASOrganization string `json:"asOrganization"`
				Country        string `json:"country"`
				Colo           string `json:"colo"`
			}
			if json.Unmarshal(b, &meta) == nil {
				probe.IP = meta.ClientIP
				probe.ISP = meta.ASOrganization
				probe.Country = meta.Country
				probe.Colo = meta.Colo
			}
		}
	}

	// 3. Body-timed download (10 MiB or 5s)
	if _, mbps, _, err := sampleDownload(ctx, httpPort, fmt.Sprintf("https://speed.cloudflare.com/__down?bytes=10485760&xenet=%d", time.Now().UnixNano()), 10*1024*1024, 5*time.Second); err == nil {
		probe.DownloadMbps = mbps
	}

	// 4. Body-timed upload (2 MiB)
	payload := make([]byte, 2*1024*1024)
	upStart := time.Now()
	if req, err := http.NewRequestWithContext(ctx, http.MethodPost, "https://speed.cloudflare.com/__up", bytes.NewReader(payload)); err == nil {
		req.Header.Set("Content-Type", "application/octet-stream")
		if resp, err := client.Do(req); err == nil {
			_, _ = io.Copy(io.Discard, io.LimitReader(resp.Body, 4096))
			_ = resp.Body.Close()
			elapsed := time.Since(upStart).Seconds()
			if resp.StatusCode == 200 && elapsed > 0 {
				probe.UploadMbps = (float64(len(payload)) * 8.0) / (elapsed * 1_000_000.0)
			}
		}
	}

	probe.OK = true
	return probe
}
