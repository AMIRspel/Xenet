package main

import (
	"errors"
	"net/http"
	"net/http/httptest"
	"testing"

	"app.xenet.desktop/internal/model"
)

func isolatedApp(t *testing.T) *App {
	t.Helper()
	dir := t.TempDir()
	t.Setenv("XDG_CONFIG_HOME", dir)
	t.Setenv("APPDATA", dir)
	t.Setenv("HOME", dir)
	return NewApp()
}

func TestDisconnectRetriesRestore(t *testing.T) {
	a := isolatedApp(t)
	a.state = "connected"
	a.activeTun = true
	if a.GetSnapshot().Mode != "tun" {
		t.Fatal("snapshot shows preferences instead of active mode")
	}
	calls := 0
	a.restoreProxy = func() error {
		calls++
		if calls == 1 {
			return errors.New("busy")
		}
		return nil
	}
	if a.Disconnect() == nil || a.state != "idle" {
		t.Fatal("restore error hidden")
	}
	if a.Disconnect() != nil || a.restoreProxy != nil || calls != 2 || a.lastErr != "" {
		t.Fatal("failed to retry restoration")
	}
}

func TestDeleteDuringRefresh(t *testing.T) {
	a := isolatedApp(t)
	started, finish := make(chan struct{}), make(chan struct{})
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		close(started)
		<-finish
		w.Write([]byte("vless://11111111-1111-4111-8111-111111111111@ok.test:443?security=tls#Keep"))
	}))
	defer server.Close()
	if _, err := a.store.Update(func(d *model.StoreData) error {
		d.Groups = []model.Group{{ID: "g", Name: "group", URL: server.URL}}
		return nil
	}); err != nil {
		t.Fatal(err)
	}
	done := make(chan error, 1)
	go func() { _, err := a.RefreshSubscription("g"); done <- err }()
	select {
	case <-started:
	case err := <-done:
		t.Fatal(err)
	}
	err := a.DeleteGroup("g")
	close(finish)
	if err != nil {
		t.Fatal(err)
	}
	if err := <-done; err == nil || err.Error() != "GROUP_NOT_FOUND" {
		t.Fatalf("unexpected result: %v", err)
	}
	if len(a.store.Load().Groups) != 0 {
		t.Fatal("deleted group restored")
	}
}
