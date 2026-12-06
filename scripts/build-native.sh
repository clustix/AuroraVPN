#!/usr/bin/env bash
set -euo pipefail
project_dir="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_HOME:?Set ANDROID_HOME to Android SDK}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK 28.0.13004108}"
mkdir -p "$project_dir/native/upstream" "$project_dir/app/libs"
core_dir="$project_dir/native/upstream/sing-box"
if [ ! -d "$core_dir/.git" ]; then
    git clone https://github.com/SagerNet/sing-box.git "$core_dir"
fi
git -C "$core_dir" checkout --detach 2dcb86941f5db01bbe296acae555a3b1f38c0441
if ! git -C "$core_dir" apply --reverse --check "$project_dir/native/patches/reality-hybrid.patch" 2>/dev/null; then
    git -C "$core_dir" apply --check "$project_dir/native/patches/reality-hybrid.patch"
    git -C "$core_dir" apply "$project_dir/native/patches/reality-hybrid.patch"
fi
cp "$project_dir/native/patches/reality_hybrid_test.go" "$core_dir/common/tls/reality_hybrid_test.go"
go install github.com/sagernet/gomobile/cmd/gomobile@v0.1.7
go install github.com/sagernet/gomobile/cmd/gobind@v0.1.7
export PATH="$(go env GOPATH)/bin:$PATH"
cd "$core_dir"
go test -tags with_utls -run '^TestRealityHybridShares' -count=1 ./common/tls
gomobile bind -ldflags="-extldflags=-Wl,-z,max-page-size=16384,-z,common-page-size=16384" -target=android/arm64 -androidapi 26 -javapkg=io.nekohasekai -libname=box -tags=with_gvisor,with_quic,with_wireguard,with_utls,with_clash_api,with_conntrack -o "$project_dir/app/libs/libbox.aar" ./experimental/libbox
cd "$project_dir/native/happ"
rustup target add aarch64-linux-android
RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-Wl,-z,common-page-size=16384" cargo ndk -t arm64-v8a -p 26 -o "$project_dir/app/src/main/jniLibs" build --release --locked
