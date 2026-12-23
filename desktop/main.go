package main

import (
	"embed"
	"log"
	"os"
	"os/signal"
	"syscall"

	"app.xenet.desktop/internal/tray"
	"github.com/wailsapp/wails/v2"
	"github.com/wailsapp/wails/v2/pkg/options"
	"github.com/wailsapp/wails/v2/pkg/options/assetserver"
	"github.com/wailsapp/wails/v2/pkg/options/linux"
	"github.com/wailsapp/wails/v2/pkg/options/windows"
)

//go:embed all:frontend/dist
var assets embed.FS

func main() {
	app := NewApp()

	// Ensure System Proxy & Xray are always cleaned up on OS termination signals.
	sigCh := make(chan os.Signal, 1)
	signal.Notify(sigCh, os.Interrupt, syscall.SIGTERM)
	go func() {
		<-sigCh
		app.shutdown(app.ctx)
		os.Exit(0)
	}()

	err := wails.Run(&options.App{
		Title:             "Xenet",
		Width:             440,
		Height:            780,
		MinWidth:          390,
		MinHeight:         620,
		HideWindowOnClose: tray.Available(),
		AssetServer: &assetserver.Options{
			Assets: assets,
		},
		BackgroundColour: &options.RGBA{R: 16, G: 18, B: 20, A: 1},
		OnStartup:        app.startup,
		OnShutdown:       app.shutdown,
		Bind: []any{
			app,
		},
		Windows: &windows.Options{
			WebviewIsTransparent: false,
			WindowIsTranslucent:  false,
			Theme:                windows.SystemDefault,
		},
		Linux: &linux.Options{
			ProgramName: "Xenet",
		},
	})
	if err != nil {
		log.Fatal(err)
	}
}
