package core

import (
	"crypto/sha256"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"sync"
)

var hostKeyLock sync.Mutex
var errHostKeyChanged = errors.New("SSH_HOST_KEY_CHANGED")
var errHostKeyStore = errors.New("SSH_HOST_KEY_STORE")

// Trust the first key for a host, port and TLS server name. Keep this
// independent of imported profiles so a subscription cannot replace trust.
func checkServerKey(dir, endpoint, fingerprint string) error {
	hostKeyLock.Lock()
	defer hostKeyLock.Unlock()
	if err := os.MkdirAll(dir, 0700); err != nil {
		return errHostKeyStore
	}
	path := filepath.Join(dir, fmt.Sprintf("%x", sha256.Sum256([]byte(endpoint))))
	f, err := os.OpenFile(path, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
	if errors.Is(err, os.ErrExist) {
		previous, err := os.ReadFile(path)
		if err != nil {
			return errHostKeyStore
		}
		if string(previous) != fingerprint {
			return errHostKeyChanged
		}
		return nil
	}
	if err != nil {
		return errHostKeyStore
	}
	_, writeErr := f.WriteString(fingerprint)
	if err := f.Close(); err != nil || writeErr != nil {
		os.Remove(path)
		return errHostKeyStore
	}
	return nil
}
