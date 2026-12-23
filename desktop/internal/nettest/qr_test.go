package nettest

import (
	"bytes"
	"image"
	"image/png"
	"testing"
)

func TestQRRejectsExtremeDimensions(t *testing.T) {
	var b bytes.Buffer
	if err := png.Encode(&b, image.NewGray(image.Rect(0, 0, 20000, 1))); err != nil {
		t.Fatal(err)
	}
	if _, err := DecodeQRImage(b.Bytes()); err == nil || err.Error() != "IMAGE_TOO_LARGE" {
		t.Fatalf("unexpected result: %v", err)
	}
}
