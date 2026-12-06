package sysnet

import "app.xenet.desktop/internal/model"

// RequestResult describes the outcome of RequestTunPermission.
type RequestResult struct {
	Granted       bool   `json:"granted"`
	Relaunching   bool   `json:"relaunching"`
	Message       string `json:"message"`
	UpdatedStatus model.TunStatus `json:"status"`
}
