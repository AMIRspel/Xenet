package store

import (
	"app.xenet.desktop/internal/model"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestUnreadableStorePreserved(t *testing.T) {
	for _, raw := range []string{"{", "null", " ", "[]"} {
		s := &Store{path: filepath.Join(t.TempDir(), "store.json")}
		if err := os.WriteFile(s.path, []byte(raw), 0600); err != nil {
			t.Fatal(err)
		}
		_, err := s.Update(func(d *model.StoreData) error { t.Fatal("mutation ran on unreadable store"); return nil })
		if err == nil {
			t.Fatal("missing error")
		}
		b, err := os.ReadFile(s.path)
		if err != nil || string(b) != raw {
			t.Fatal("original lost")
		}
	}
}
func TestNewStoreRoundTrip(t *testing.T) {
	s := &Store{path: filepath.Join(t.TempDir(), "store.json")}
	d, err := s.Update(func(d *model.StoreData) error { d.Profiles = []model.Profile{{ID: "first"}}; return nil })
	if err != nil || d.Selected != "first" || s.Load().Selected != "first" {
		t.Fatalf("invalid selection %q %v", d.Selected, err)
	}
}

func TestRemoveHistoryOnLoad(t *testing.T) {
	s := &Store{path: filepath.Join(t.TempDir(), "store.json")}
	raw := `{"profiles":[{"id":"p"}],"selected":"p","options":{"disableLearning":false,"sharedHistory":false},"history":[{"network":"secret"}],"historyEpoch":3,"results":{"p":{"ping":45}}}`
	if err := os.WriteFile(s.path, []byte(raw), 0600); err != nil {
		t.Fatal(err)
	}
	s.Load()
	b, err := os.ReadFile(s.path)
	if err != nil {
		t.Fatal(err)
	}
	for _, key := range []string{"history", "secret", "disableLearning", "sharedHistory"} {
		if strings.Contains(string(b), key) {
			t.Fatal(string(b))
		}
	}
	d := s.Load()
	if len(d.Profiles) != 1 || d.Selected != "p" || d.Results["p"].Ping != 45 {
		t.Fatal(string(b))
	}
}
