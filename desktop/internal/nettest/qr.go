package nettest

import (
	"bytes"
	"errors"
	"image"
	_ "image/gif"
	_ "image/jpeg"
	_ "image/png"
	"strings"

	"github.com/makiuchi-d/gozxing"
	"github.com/makiuchi-d/gozxing/qrcode"
)

// DecodeQRImage decodes a QR code from PNG, JPEG, or GIF image bytes.
func DecodeQRImage(raw []byte) (string, error) {
	if len(raw) == 0 {
		return "", errors.New("EMPTY_IMAGE")
	}
	img, _, err := image.Decode(bytes.NewReader(raw))
	if err != nil {
		return "", errors.New("UNSUPPORTED_IMAGE")
	}
	bmp, err := gozxing.NewBinaryBitmapFromImage(img)
	if err != nil {
		return "", errors.New("QR_NOT_FOUND")
	}
	reader := qrcode.NewQRCodeReader()
	hints := map[gozxing.DecodeHintType]interface{}{
		gozxing.DecodeHintType_TRY_HARDER: true,
	}
	res, err := reader.Decode(bmp, hints)
	if err != nil || res == nil || strings.TrimSpace(res.GetText()) == "" {
		return "", errors.New("QR_NOT_FOUND")
	}
	return strings.TrimSpace(res.GetText()), nil
}
