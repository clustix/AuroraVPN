//go:build with_utls

package tls

import (
	"bytes"
	"net"
	"testing"

	utls "github.com/metacubex/utls"
)

func TestRealityHybridSharesChrome(t *testing.T) {
	local, remote := net.Pipe()
	defer local.Close()
	defer remote.Close()
	conn := utls.UClient(local, &utls.Config{ServerName: "example.org"}, utls.HelloChrome_Auto)
	if err := conn.BuildHandshakeState(); err != nil {
		t.Fatal(err)
	}
	if !realityHasHybridShares(conn.Extensions) {
		t.Fatal("missing paired hybrid and X25519 shares")
	}
	keys := conn.HandshakeState.State13.KeyShareKeys
	if keys == nil || keys.Ecdhe == nil {
		t.Fatal("missing standalone X25519 key")
	}
	for _, ext := range conn.Extensions {
		if shares, ok := ext.(*utls.KeyShareExtension); ok {
			hybridIndex, x25519Index := -1, -1
			for i, share := range shares.KeyShares {
				if share.Group == utls.X25519MLKEM768 {
					hybridIndex = i
				}
				if share.Group == utls.X25519 {
					x25519Index = i
					if !bytes.Equal(share.Data, keys.Ecdhe.PublicKey().Bytes()) {
						t.Fatal("standalone key mismatch")
					}
				}
			}
			if hybridIndex < 0 || x25519Index <= hybridIndex {
				t.Fatal("hybrid share must precede standalone X25519")
			}
		}
	}
}

func TestRealityHybridSharesRejectIncomplete(t *testing.T) {
	if realityHasHybridShares([]utls.TLSExtension{
		&utls.SupportedCurvesExtension{Curves: []utls.CurveID{utls.X25519MLKEM768, utls.X25519}},
		&utls.KeyShareExtension{KeyShares: []utls.KeyShare{{Group: utls.X25519, Data: make([]byte, 32)}}},
	}) {
		t.Fatal("incomplete hybrid advertised")
	}
}
