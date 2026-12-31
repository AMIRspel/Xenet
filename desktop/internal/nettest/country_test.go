package nettest

import "testing"

func TestCountryTraceAndMetadata(t *testing.T) {
	for _, test := range []struct{ body, want string }{
		{"fl=456\r\nloc=IR\r\ncolo=FRA\r\n", "IR"},
		{`{"country":"de","city":"Frankfurt"}`, "DE"},
		{"nl\n", "NL"},
		{"colo=IR", ""},
		{"loc=XX", ""},
		{"loc=ZZ", ""},
		{"loc=USA", ""},
		{"<html>Denied</html>", ""},
		{"", ""},
	} {
		if got := parseCountry([]byte(test.body)); got != test.want {
			t.Errorf("parseCountry(%q) = %q, want %q", test.body, got, test.want)
		}
	}
}
