package main

import (
	"archive/tar"
	"archive/zip"
	"bytes"
	"compress/gzip"
	"errors"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"

	"app.xenet.desktop/internal/nettest"
	"app.xenet.desktop/internal/store"
	wailsrt "github.com/wailsapp/wails/v2/pkg/runtime"
)

type updateState struct {
	sync.Mutex
	result nettest.UpdateResult
	data   []byte
}

// The webview never supplies a URL, a filesystem path or a digest.
func (a *App) DownloadUpdate(tag string) error {
	u := &a.updates
	if !u.TryLock() {
		return errors.New("An update is in progress")
	}
	defer u.Unlock()
	if u.result.LatestVersion != tag {
		return errors.New("Check for updates again")
	}
	a.mu.Lock()
	port := 0
	if a.state == "connected" && a.engine != nil {
		port = a.engine.HTTPPort
	}
	a.mu.Unlock()
	var err error
	if u.data == nil {
		u.data, err = nettest.DownloadUpdate(a.ctx, u.result, port, func(n int) { wailsrt.EventsEmit(a.ctx, "update-progress", n) })
	}
	return err
}
func (a *App) InstallUpdate(tag string) error {
	u := &a.updates
	if !u.TryLock() {
		return errors.New("Update in progress")
	}
	defer u.Unlock()
	if u.data == nil || u.result.LatestVersion != tag {
		return errors.New("Download the update first")
	}
	if store.ConfigName != "Xenet" {
		return errors.New("Install updates from the official Xenet app, not QA.")
	}
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	if strings.HasSuffix(u.result.Asset.Name, ".deb") {
		dir, err := os.UserCacheDir()
		if err != nil {
			return err
		}
		dir = filepath.Join(dir, "Xenet", "updates")
		if err = os.MkdirAll(dir, 0700); err != nil {
			return err
		}
		tmp, err := os.CreateTemp(dir, "*.part")
		if err != nil {
			return err
		}
		defer os.Remove(tmp.Name())
		_, err = tmp.Write(u.data)
		closeErr := tmp.Close()
		if err != nil {
			return err
		}
		if closeErr != nil {
			return closeErr
		}
		path := filepath.Join(dir, u.result.Asset.Name)
		if err = os.Rename(tmp.Name(), path); err != nil {
			return err
		}
		if err = a.Disconnect(); err != nil {
			return err
		}
		if err = exec.Command("/usr/bin/xdg-open", path).Run(); err != nil {
			return errors.New("Open the downloaded package with a Debian installer: " + path)
		}
		return nil
	}
	dir := filepath.Dir(exe)
	stage, err := os.MkdirTemp(dir, ".xenet-update-")
	if err != nil {
		return errors.New("Xenet needs a writable installation folder")
	}
	defer os.RemoveAll(stage)
	files, err := unpackUpdate(stage, u.data, runtime.GOOS == "windows")
	if err != nil {
		return err
	}
	if filepath.Base(exe) != files[len(files)-1] {
		return errors.New("Restore the original Xenet executable name before updating")
	}
	a.lifecycle.Lock()
	defer a.lifecycle.Unlock()
	if err = a.disconnectLocked(); err != nil {
		return err
	}
	if err = replaceUpdate(dir, stage, files, func() error {
		cmd := exec.Command(exe)
		cmd.Dir = dir
		return cmd.Start()
	}); err != nil {
		return err
	}
	go wailsrt.Quit(a.ctx)
	return nil
}

// Extract only known top-level files. Never trust paths or modes from archives.
func unpackUpdate(dir string, data []byte, windows bool) ([]string, error) {
	files := []string{"geoip.dat", "geosite.dat", "xray", "Xenet"}
	if windows {
		files = []string{"geoip.dat", "geosite.dat", "Wintun-LICENSE.txt", "wintun.dll", "xray.exe", "Xenet.exe"}
	}
	remaining := int64(300 << 20)
	wanted := map[string]bool{}
	for _, f := range files {
		wanted[f] = true
	}
	invalid := errors.New("Invalid update archive")
	save := func(name string, in io.Reader) error {
		name = strings.TrimPrefix(name, "./")
		if !wanted[name] {
			return invalid
		}
		delete(wanted, name)
		mode := os.FileMode(0644)
		if name == "Xenet" || name == "xray" || strings.HasSuffix(name, ".exe") {
			mode = 0755
		}
		f, err := os.OpenFile(filepath.Join(dir, name), os.O_CREATE|os.O_EXCL|os.O_WRONLY, mode)
		if err != nil {
			return err
		}
		n, err := io.Copy(f, io.LimitReader(in, remaining+1))
		closeErr := f.Close()
		if err != nil {
			return err
		}
		if closeErr != nil {
			return closeErr
		}
		remaining -= n
		if n == 0 || remaining < 0 {
			return invalid
		}
		return nil
	}
	if windows {
		z, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
		if err != nil {
			return nil, err
		}
		for _, f := range z.File {
			if !f.Mode().IsRegular() {
				return nil, invalid
			}
			reader, err := f.Open()
			if err != nil {
				return nil, err
			}
			err = save(f.Name, reader)
			reader.Close()
			if err != nil {
				return nil, err
			}
		}
	} else {
		gz, err := gzip.NewReader(bytes.NewReader(data))
		if err != nil {
			return nil, err
		}
		defer gz.Close()
		tr := tar.NewReader(gz)
		for {
			h, err := tr.Next()
			if err == io.EOF {
				break
			}
			if err != nil {
				return nil, err
			}
			if h.Typeflag == tar.TypeDir && h.Name == "./" {
				continue
			}
			if h.Typeflag != tar.TypeReg {
				return nil, invalid
			}
			if err = save(h.Name, tr); err != nil {
				return nil, err
			}
		}
	}
	if len(wanted) != 0 {
		return nil, invalid
	}
	return files, nil
}

// Preserve the previous bundle until the replacement process has started.
func replaceUpdate(dir, stage string, files []string, start func() error) (err error) {
	backup, e := os.MkdirTemp(dir, ".xenet-previous-")
	if e != nil {
		return e
	}
	var moved, installed []string
	defer func() {
		if err != nil {
			for _, name := range installed {
				os.Remove(filepath.Join(dir, name))
			}
			for _, name := range moved {
				if e := os.Rename(filepath.Join(backup, name), filepath.Join(dir, name)); e != nil {
					err = errors.New("Restore the previous files from " + backup)
				}
			}
			os.Remove(backup)
		} else {
			os.RemoveAll(backup)
		}
	}()
	for _, name := range files {
		path := filepath.Join(dir, name)
		info, e := os.Lstat(path)
		if e == nil {
			if !info.Mode().IsRegular() {
				return errors.New("Unexpected file in Xenet folder")
			}
			if e = os.Rename(path, filepath.Join(backup, name)); e != nil {
				return e
			}
			moved = append(moved, name)
		} else if !os.IsNotExist(e) {
			return e
		}
		if e = os.Rename(filepath.Join(stage, name), path); e != nil {
			return e
		}
		installed = append(installed, name)
	}
	return start()
}
