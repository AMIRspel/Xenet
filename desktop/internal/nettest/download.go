package nettest

import (
	"context"
	"crypto/sha256"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"regexp"
	"runtime"
	"strings"
	"time"
)

type ReleaseAsset struct {
	Name   string `json:"name"`
	Size   int64  `json:"size"`
	Digest string `json:"digest"`
}

func platformSuffix() string {
	if runtime.GOARCH != "amd64" {
		return ""
	}
	exe, _ := os.Executable()
	switch runtime.GOOS {
	case "windows":
		return "windows-amd64.zip"
	case "linux":
		if exe == "/opt/xenet/Xenet" {
			return "linux-amd64.deb"
		}
		return "linux-amd64.tar.gz"
	}
	return ""
}
func chooseAsset(tag, suffix string, assets []ReleaseAsset) ReleaseAsset {
	if suffix != "" && regexp.MustCompile(`^v?[0-9]+[.][0-9]+[.][0-9]+$`).MatchString(tag) {
		name := "Xenet-" + strings.TrimPrefix(tag, "v") + "-" + suffix
		for _, a := range assets {
			if a.Name == name && a.Size > 0 && a.Size <= 100<<20 && regexp.MustCompile(`^sha256:[a-f0-9]{64}$`).MatchString(a.Digest) {
				return a
			}
		}
	}
	return ReleaseAsset{}
}
func DownloadUpdate(ctx context.Context, r UpdateResult, port int, progress func(int)) ([]byte, error) {
	a := r.Asset
	if !r.OK || !r.UpdateAvailable || a.Name == "" || chooseAsset(r.LatestVersion, platformSuffix(), []ReleaseAsset{a}) != a || port < 0 || port > 65535 {
		return nil, errors.New("No verified package available")
	}
	tr := &http.Transport{Proxy: http.ProxyFromEnvironment}
	defer tr.CloseIdleConnections()
	if port > 0 {
		u, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", port))
		tr.Proxy = http.ProxyURL(u)
	}
	client := http.Client{Transport: tr, Timeout: 10 * time.Minute, CheckRedirect: func(req *http.Request, via []*http.Request) error {
		if len(via) <= 4 && req.URL.Scheme == "https" && req.URL.User == nil {
			switch req.URL.Host {
			case "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com":
				return nil
			}
		}
		return http.ErrUseLastResponse
	}}
	req, err := http.NewRequestWithContext(ctx, "GET", "https://github.com/AMIRspel/Xenet/releases/download/"+r.LatestVersion+"/"+a.Name, nil)
	if err != nil {
		return nil, err
	}
	resp, err := client.Do(req)
	if err != nil {
		return nil, errors.New("Download failed. Check your connection.")
	}
	defer resp.Body.Close()
	if resp.StatusCode != 200 {
		return nil, errors.New("Release file unavailable")
	}
	return readVerified(resp.Body, a, progress)
}
func readVerified(in io.Reader, a ReleaseAsset, progress func(int)) ([]byte, error) {
	data := make([]byte, a.Size+1)
	n, last := 0, -1
	for n < len(data) {
		count, err := in.Read(data[n:])
		n += count
		p := int(int64(n) * 100 / a.Size)
		if p != last && p <= 100 {
			progress(p)
			last = p
		}
		if err == io.EOF {
			break
		}
		if err != nil {
			return nil, errors.New("Download interrupted")
		}
	}
	if int64(n) != a.Size || fmt.Sprintf("sha256:%x", sha256.Sum256(data[:n])) != a.Digest {
		return nil, errors.New("File verification failed")
	}
	return data[:n], nil
}
