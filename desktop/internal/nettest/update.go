package nettest

import (
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"
)

const (
	LatestReleaseAPI = "https://api.github.com/repos/AMIRspel/Xenet/releases/latest"
	LatestReleaseURL = "https://github.com/AMIRspel/Xenet/releases/latest"
)

// UpdateResult holds the GitHub release update check outcome.
type UpdateResult struct {
	Notes           string       `json:"notes"`
	Asset           ReleaseAsset `json:"asset"`
	OK              bool         `json:"ok"`
	UpdateAvailable bool         `json:"updateAvailable"`
	CurrentVersion  string       `json:"currentVersion"`
	LatestVersion   string       `json:"latestVersion"`
	ReleaseURL      string       `json:"releaseUrl"`
	Error           string       `json:"error"`
}

// Keep the selected route even when the proxy fails.
func CheckForUpdates(ctx context.Context, currentVersion string, proxyPort int) UpdateResult {
	if proxyPort < 0 || proxyPort > 65535 {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: "BAD_PORT"}
	}
	tr := &http.Transport{Proxy: http.ProxyFromEnvironment}
	defer tr.CloseIdleConnections()
	if proxyPort > 0 {
		pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", proxyPort))
		tr.Proxy = http.ProxyURL(pu)
	}
	client := &http.Client{Transport: tr, Timeout: 12 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, LatestReleaseAPI, nil)
	if err != nil {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: "BAD_URL"}
	}
	req.Header.Set("Accept", "application/vnd.github+json")
	req.Header.Set("User-Agent", "Xenet/"+currentVersion)

	resp, err := client.Do(req)
	if err != nil {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: "NETWORK"}
	}
	defer resp.Body.Close()
	if resp.StatusCode < 200 || resp.StatusCode >= 300 {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: fmt.Sprintf("HTTP_%d", resp.StatusCode)}
	}
	b, err := io.ReadAll(io.LimitReader(resp.Body, 256*1024))
	if err != nil {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: "NETWORK"}
	}
	var payload struct {
		TagName string         `json:"tag_name"`
		Body    string         `json:"body"`
		Assets  []ReleaseAsset `json:"assets"`
	}
	if err := json.Unmarshal(b, &payload); err != nil || strings.TrimSpace(payload.TagName) == "" {
		return UpdateResult{CurrentVersion: currentVersion, ReleaseURL: LatestReleaseURL, Error: "BAD_RESPONSE"}
	}
	return UpdateResult{
		OK:    true,
		Notes: strings.TrimSpace(payload.Body), Asset: chooseAsset(payload.TagName, platformSuffix(), payload.Assets),
		UpdateAvailable: IsNewerVersion(payload.TagName, currentVersion),
		CurrentVersion:  currentVersion,
		LatestVersion:   strings.TrimSpace(payload.TagName),
		ReleaseURL:      LatestReleaseURL,
	}
}

// IsNewerVersion returns true when latest > current (ignoring leading 'v').
func IsNewerVersion(latest, current string) bool {
	a := parseSemver(latest)
	b := parseSemver(current)
	for i := 0; i < 3; i++ {
		if a[i] != b[i] {
			return a[i] > b[i]
		}
	}
	return false
}

func parseSemver(v string) [3]int {
	var out [3]int
	v = strings.TrimSpace(strings.TrimPrefix(strings.TrimPrefix(v, "v"), "V"))
	if i := strings.IndexByte(v, '-'); i >= 0 {
		v = v[:i]
	}
	parts := strings.Split(v, ".")
	for i := 0; i < len(parts) && i < 3; i++ {
		n, _ := strconv.Atoi(parts[i])
		out[i] = n
	}
	return out
}
