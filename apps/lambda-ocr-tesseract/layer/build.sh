#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
image="formkiq/layer-tesseract:arm64"
archive="layer-tesseract-5.5.2-arm64.zip"
docker build --platform linux/arm64 -t "$image" .
container=$(docker create --platform linux/arm64 "$image")
trap 'docker rm "$container" >/dev/null' EXIT
mkdir -p ../build/distributions/api
docker cp "$container:/layers/$archive" "../build/distributions/api/$archive"
