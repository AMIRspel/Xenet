//go:build !linux

package tray

func Available() bool { return true }
