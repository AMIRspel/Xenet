package sysnet

import "errors"

type setting struct {
	value string
	read  func() (string, error)
	write func(string) error
}

// Read all original values before making changes. Enable proxy mode last.
// Restore in reverse order, leaving subsequent manual changes alone.
func applyProxy(settings []setting) (func() error, error) {
	old := make([]string, len(settings))
	for i, s := range settings {
		v, err := s.read()
		if err != nil {
			return nil, err
		}
		old[i] = v
	}
	applied := 0
	restore := func() error {
		var result error
		for i := applied - 1; i >= 0; i-- {
			s := settings[i]
			current, err := s.read()
			if err == nil && current == s.value && current != old[i] {
				err = s.write(old[i])
			}
			result = errors.Join(result, err)
		}
		return result
	}
	for i, s := range settings {
		applied = i + 1
		if old[i] == s.value {
			continue
		}
		if err := s.write(s.value); err != nil {
			return nil, errors.Join(err, restore())
		}
		if current, err := s.read(); err != nil || current != s.value {
			return nil, errors.Join(errors.New("proxy setting not applied"), err, restore())
		}
	}
	return restore, nil
}
