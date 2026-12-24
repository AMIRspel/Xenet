package main

import (
	"golang.org/x/sys/windows"
	"net"
	"unsafe"
)

func networkIdentity(iface net.Interface) string {
	size := uint32(16384)
	for i := 0; i < 3 && size >= uint32(unsafe.Sizeof(windows.IpAdapterAddresses{})) && size <= 1<<20; i++ {
		buf := make([]byte, size)
		first := (*windows.IpAdapterAddresses)(unsafe.Pointer(&buf[0]))
		err := windows.GetAdaptersAddresses(windows.AF_UNSPEC, 0, 0, first, &size)
		if err == windows.ERROR_BUFFER_OVERFLOW {
			continue
		}
		if err != nil {
			break
		}
		for a := first; a != nil; a = a.Next {
			if int(a.IfIndex) == iface.Index && a.NetworkGuid != (windows.GUID{}) {
				return a.NetworkGuid.String()
			}
		}
		break
	}
	return iface.Name
}
