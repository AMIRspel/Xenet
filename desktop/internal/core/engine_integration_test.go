package core

import (
	"net"
	"os"
	"strconv"
	"testing"
	"time"

	"app.xenet.desktop/internal/model"
	"app.xenet.desktop/internal/parser"
)

// Exercise a packaged core without changing system proxy settings or dialing a remote server.
func TestLocalEngineLifecycle(t *testing.T) {
	if os.Getenv("XENET_TEST_CORE") != "1" {
		t.Skip("requires the packaged xray executable in PATH")
	}
	profiles, err := parser.Batch("vless://11111111-1111-4111-8111-111111111111@127.0.0.1:443?security=tls#Local", "manual")
	if err != nil || len(profiles) != 1 {
		t.Fatalf("fixture: %v", err)
	}
	inst, err := Start(profiles[0], model.DefaultOptions(), false, false)
	if err != nil {
		t.Fatal(err)
	}
	defer inst.Stop()
	for _, port := range []int{inst.HTTPPort, inst.SocksPort} {
		c, err := net.DialTimeout("tcp", net.JoinHostPort("127.0.0.1", strconv.Itoa(port)), time.Second)
		if err != nil {
			t.Fatal(err)
		}
		c.Close()
	}
	inst.Stop()
	if inst.Alive() {
		t.Error("engine still running")
	}
	if _, err := os.Stat(inst.configFile); !os.IsNotExist(err) {
		t.Error("temporary config left behind")
	}
}
