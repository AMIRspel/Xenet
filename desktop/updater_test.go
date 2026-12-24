package main

import (
	"archive/zip"
	"bytes"
	"errors"
	"os"
	"path/filepath"
	"testing"
)

func TestInstallRollback(t *testing.T) {
	dir, stage := t.TempDir(), t.TempDir()
	files := []string{"xray", "Xenet"}
	for _, name := range files {
		if err := os.WriteFile(filepath.Join(dir, name), []byte("old"), 0700); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(filepath.Join(stage, name), []byte("new"), 0700); err != nil {
			t.Fatal(err)
		}
	}
	failure := errors.New("restart failed")
	if err := replaceUpdate(dir, stage, files, func() error { return failure }); err != failure {
		t.Fatal(err)
	}
	for _, name := range files {
		data, err := os.ReadFile(filepath.Join(dir, name))
		if err != nil || string(data) != "old" {
			t.Fatal(name)
		}
	}
}
func TestWindowsUpdateArchive(t *testing.T) {
	for _, extra := range []string{"", "../outside", "Xenet.exe"} {
		var buf bytes.Buffer
		w := zip.NewWriter(&buf)
		for _, f := range []string{"geoip.dat", "geosite.dat", "Wintun-LICENSE.txt", "wintun.dll", "xray.exe", "Xenet.exe", extra} {
			if f == "" {
				continue
			}
			b, e := w.Create(f)
			if e != nil {
				t.Fatal(e)
			}
			b.Write([]byte("test"))
		}
		if e := w.Close(); e != nil {
			t.Fatal(e)
		}
		_, e := unpackUpdate(t.TempDir(), buf.Bytes(), true)
		if (e == nil) != (extra == "") {
			t.Fatal(extra, e)
		}
	}
}
