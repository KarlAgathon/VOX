#!/usr/bin/env bash
set -euo pipefail
mkdir -p build/endpoint
cp app/src/main/cpp/endpoint.rs build/endpoint/
cat > build/endpoint/Cargo.toml <<'TOML'
[package]
name = "vox_endpoint"
version = "0.1.0"
edition = "2024"
[lib]
path = "endpoint.rs"
crate-type = ["staticlib"]
[dependencies]
tinyasr = { path = "../tinyasr", features = ["c-api"] }
[profile.release]
lto = "thin"
codegen-units = 1
panic = "abort"
TOML
export RUSTFLAGS="--remap-path-prefix=$PWD=/vox"
cargo build --manifest-path build/endpoint/Cargo.toml --release "$@"
