package store

import (
	"app.xenet.desktop/internal/model"
	"os"
	"path/filepath"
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
