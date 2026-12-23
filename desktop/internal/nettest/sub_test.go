package nettest

import (
	"context"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestSubscriptionRedirectPrivacy(t *testing.T) {
	target := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Referer() != "" {
			t.Error("subscription address forwarded")
		}
		w.Write([]byte("ok"))
	}))
	defer target.Close()
	origin := httptest.NewServer(http.RedirectHandler(target.URL, http.StatusFound))
	defer origin.Close()
	body, _, err := FetchSubscription(context.Background(), origin.URL+"/private?key=secret", 0)
	if err != nil || body != "ok" {
		t.Fatalf("redirect: %q %v", body, err)
	}
}

func TestSubscriptionSize(t *testing.T) {
	for _, extra := range []int{0, 1} {
		server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			w.Write([]byte(strings.Repeat("x", (4<<20)+extra)))
		}))
		body, _, err := FetchSubscription(context.Background(), server.URL, 0)
		server.Close()
		if extra == 0 && (err != nil || len(body) != 4<<20) {
			t.Error("valid payload rejected")
		}
		if extra == 1 && (err == nil || body != "") {
			t.Error("partial subscription accepted")
		}
	}
}

func TestUnicodeTitles(t *testing.T) {
	name := strings.Repeat("🌐", 65)
	if DecodeProfileTitle(name) != strings.Repeat("🌐", 64) || AutoSubscriptionName("https://example.org/#"+name) != strings.Repeat("🌐", 48) {
		t.Error("title clipped by byte length")
	}
}
