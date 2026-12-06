#!/usr/bin/env bash
set -euo pipefail
project_dir="$(cd "$(dirname "$0")/.." && pwd)"
cd "$project_dir/native/happ"
cargo test --locked
cargo build --locked
case "$(uname -s)" in
    Linux) library="$PWD/target/debug/libaurora_happ.so" ;;
    Darwin) library="$PWD/target/debug/libaurora_happ.dylib" ;;
    *) exit 1 ;;
esac
mkdir -p target/jni-test
javac -d target/jni-test tests/jni/HappNative.java
java -cp target/jni-test dev.clustix.aurora.crypto.HappNative "$library"
