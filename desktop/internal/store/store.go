package store

import (
	"encoding/json"
	"errors"
	"os"
	"path/filepath"
	"sync"

	"app.xenet.desktop/internal/model"
)

// Store manages atomic persistence of profiles, groups, test results, and options.
type Store struct {
	mu   sync.Mutex
	path string
}

// New opens (or initializes) the Xenet desktop store in the user's OS config directory.
func New() (*Store, error) {
	dir, err := os.UserConfigDir()
	if err != nil {
		dir = "."
	}
	appDir := filepath.Join(dir, "Xenet")
	if err := os.MkdirAll(appDir, 0o700); err != nil {
		return nil, err
	}
	return &Store{path: filepath.Join(appDir, "store.json")}, nil
}

func defaultData() model.StoreData {
	return model.StoreData{
		Profiles: []model.Profile{},
		Groups:   []model.Group{},
		Selected: "",
		Results:  map[string]model.TestResult{},
		Options:  model.DefaultOptions(),
	}
}

func (s *Store) loadUnlocked() model.StoreData {
	b, err := os.ReadFile(s.path)
	if err != nil {
		return defaultData()
	}
	d := defaultData()
	if err := json.Unmarshal(b, &d); err != nil {
		return defaultData()
	}
	if d.Profiles == nil {
		d.Profiles = []model.Profile{}
	}
	if d.Groups == nil {
		d.Groups = []model.Group{}
	}
	if d.Results == nil {
		d.Results = map[string]model.TestResult{}
	}
	if d.Options.DNS == "" {
		d.Options = model.DefaultOptions()
	}
	if d.Options.Mode != "proxy" && d.Options.Mode != "tun" {
		d.Options.Mode = "proxy"
	}
	if d.Options.MTU < 1280 || d.Options.MTU > 1500 {
		d.Options.MTU = 1400
	}
	if d.Options.Theme == "" {
		d.Options.Theme = "system"
	}
	return d
}

func (s *Store) saveUnlocked(d model.StoreData) error {
	if d.Profiles == nil {
		d.Profiles = []model.Profile{}
	}
	if d.Groups == nil {
		d.Groups = []model.Group{}
	}
	if d.Results == nil {
		d.Results = map[string]model.TestResult{}
	}
	// Validate selected profile & prune stale results
	valid := map[string]bool{}
	foundSel := false
	for _, p := range d.Profiles {
		valid[p.ID] = true
		if p.ID == d.Selected {
			foundSel = true
		}
	}
	if !foundSel {
		if len(d.Profiles) > 0 {
			d.Selected = d.Profiles[0].ID
		} else {
			d.Selected = ""
		}
	}
	for id := range d.Results {
		if !valid[id] {
			delete(d.Results, id)
		}
	}

	b, err := json.MarshalIndent(d, "", "  ")
	if err != nil {
		return err
	}
	tmp := s.path + ".tmp"
	if err := os.WriteFile(tmp, b, 0o600); err != nil {
		return err
	}
	return os.Rename(tmp, s.path)
}

// Load returns a snapshot of the stored data.
func (s *Store) Load() model.StoreData {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.loadUnlocked()
}

// Update atomically loads, mutates, validates, and persists the store.
func (s *Store) Update(fn func(d *model.StoreData) error) (model.StoreData, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	d := s.loadUnlocked()
	if fn != nil {
		if err := fn(&d); err != nil {
			return d, err
		}
	}
	if err := s.saveUnlocked(d); err != nil {
		return d, err
	}
	return s.loadUnlocked(), nil
}

// ReplaceGroup atomically replaces a subscription group's profiles and clears its stale results.
func ReplaceGroup(d *model.StoreData, id, name, rawURL string, incoming []model.Profile, updatedMs, upload, download, total, expire int64) error {
	kept := make([]model.Profile, 0, len(d.Profiles)+len(incoming))
	for _, p := range d.Profiles {
		if p.Group == id {
			delete(d.Results, p.ID)
		} else {
			kept = append(kept, p)
		}
	}
	if len(kept)+len(incoming) > 300 {
		return errors.New("LIMIT_EXCEEDED")
	}
	for i := range incoming {
		incoming[i].Group = id
		kept = append(kept, incoming[i])
	}
	d.Profiles = kept

	replaced := false
	for i := range d.Groups {
		if d.Groups[i].ID == id {
			d.Groups[i].Name = name
			d.Groups[i].URL = rawURL
			d.Groups[i].Updated = updatedMs
			if upload > 0 || download > 0 || total > 0 || expire > 0 {
				d.Groups[i].Upload = upload
				d.Groups[i].Download = download
				d.Groups[i].Total = total
				d.Groups[i].Expire = expire
			}
			replaced = true
			break
		}
	}
	if !replaced {
		d.Groups = append(d.Groups, model.Group{
			ID: id, Name: name, URL: rawURL, Updated: updatedMs,
			Upload: upload, Download: download, Total: total, Expire: expire,
		})
	}
	return nil
}
