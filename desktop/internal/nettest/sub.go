package nettest

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"
)

// SubMeta holds parsed Subscription-Userinfo quota & expiry fields.
type SubMeta struct {
	Upload   int64
	Download int64
	Total    int64
	Expire   int64
}

// ParseSubMeta parses standard Subscription-Userinfo header values.
func ParseSubMeta(header string) SubMeta {
	var m SubMeta
	for _, part := range strings.Split(header, ";") {
		kv := strings.SplitN(strings.TrimSpace(part), "=", 2)
		if len(kv) != 2 {
			continue
		}
		k := strings.ToLower(strings.TrimSpace(kv[0]))
		vStr := strings.TrimSpace(kv[1])
		v, err := strconv.ParseInt(vStr, 10, 64)
		if err != nil {
			if f, ferr := strconv.ParseFloat(vStr, 64); ferr == nil && f >= 0 {
				v = int64(f)
			} else {
				continue
			}
		}
		if v < 0 {
			continue
		}
		switch k {
		case "upload":
			m.Upload = v
		case "download":
			m.Download = v
		case "total":
			m.Total = v
		case "expire":
			m.Expire = v
		}
	}
	return m
}

// FetchSubscription downloads a raw subscription payload and parses Subscription-Userinfo if present.
func FetchSubscription(ctx context.Context, rawURL string, proxyPort int) (string, SubMeta, error) {
	u, err := url.Parse(strings.TrimSpace(rawURL))
	if err != nil || (u.Scheme != "http" && u.Scheme != "https") || u.Host == "" {
		return "", SubMeta{}, errors.New("BAD_URL")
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
		return "", SubMeta{}, errors.New("BAD_URL")
	}
	req.Header.Set("User-Agent", "Xenet/1.7")
	req.Header.Set("Accept", "text/plain, application/json, */*")
	req.Header.Set("Cache-Control", "no-cache")

	resp, err := client.Do(req)
	if err != nil {
		return "", SubMeta{}, errors.New("NETWORK")
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return "", SubMeta{}, fmt.Errorf("HTTP_%d", resp.StatusCode)
	}
	meta := ParseSubMeta(resp.Header.Get("Subscription-Userinfo"))
	b, err := io.ReadAll(io.LimitReader(resp.Body, 4*1024*1024))
	if err != nil {
		return "", SubMeta{}, errors.New("NETWORK")
	}
	body := strings.TrimSpace(strings.TrimPrefix(string(b), "\uFEFF"))
	low := strings.ToLower(body)
	if strings.HasPrefix(low, "<!doctype html") || strings.HasPrefix(low, "<html") {
		return "", SubMeta{}, errors.New("SUBSCRIPTION_HTML")
	}
	return body, meta, nil
}

// IsSubDue returns true if a subscription group needs an automatic refresh.
func IsSubDue(updatedMs int64, intervalHours int, nowMs int64) bool {
	if intervalHours <= 0 {
		return false
	}
	return updatedMs <= 0 || (nowMs-updatedMs) >= int64(intervalHours)*3600*1000
}
