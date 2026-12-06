package nettest

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strings"
	"time"
)

// FetchSubscription downloads a raw subscription payload (optionally through an active local HTTP proxy).
func FetchSubscription(ctx context.Context, rawURL string, proxyPort int) (string, error) {
	u, err := url.Parse(strings.TrimSpace(rawURL))
	if err != nil || (u.Scheme != "http" && u.Scheme != "https") || u.Host == "" {
		return "", errors.New("BAD_URL")
	}
	tr := &http.Transport{
		Proxy: http.ProxyFromEnvironment,
	}
	if proxyPort > 0 {
		pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", proxyPort))
		tr.Proxy = http.ProxyURL(pu)
	}
	client := &http.Client{
		Transport: tr,
		Timeout:   25 * time.Second,
		CheckRedirect: func(req *http.Request, via []*http.Request) error {
			if len(via) >= 5 {
				return errors.New("TOO_MANY_REDIRECTS")
			}
			if via[len(via)-1].URL.Scheme == "https" && req.URL.Scheme != "https" {
				return errors.New("HTTPS_DOWNGRADE")
			}
			return nil
		},
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if err != nil {
		return "", errors.New("BAD_URL")
	}
	req.Header.Set("User-Agent", "Xenet/1.3")
	req.Header.Set("Accept", "text/plain, application/json, */*")
	req.Header.Set("Cache-Control", "no-cache")

	resp, err := client.Do(req)
	if err != nil {
		return "", errors.New("NETWORK")
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return "", fmt.Errorf("HTTP_%d", resp.StatusCode)
	}
	b, err := io.ReadAll(io.LimitReader(resp.Body, 4*1024*1024))
	if err != nil {
		return "", errors.New("NETWORK")
	}
	body := strings.TrimSpace(strings.TrimPrefix(string(b), "\uFEFF"))
	low := strings.ToLower(body)
	if strings.HasPrefix(low, "<!doctype html") || strings.HasPrefix(low, "<html") {
		return "", errors.New("SUBSCRIPTION_HTML")
	}
	return body, nil
}

// IsSubDue returns true if a subscription group needs an automatic refresh.
func IsSubDue(updatedMs int64, intervalHours int, nowMs int64) bool {
	if intervalHours <= 0 {
		return false
	}
	return updatedMs <= 0 || (nowMs-updatedMs) >= int64(intervalHours)*3600*1000
}
