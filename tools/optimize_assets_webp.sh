#!/usr/bin/env bash
# Convert PNG/JPG images under a book's assets/img directory into compact WebP files.
# For audio assets compatible with Android 4.4.2 (API 19), use AAC-LC mono .m4a:
#   ffmpeg -i input.wav -c:a aac -ac 1 -b:a 64k output.m4a
set -euo pipefail

IMG_DIR="${1:-assets/img}"
QUALITY="${2:-82}"

if [ ! -d "$IMG_DIR" ]; then
  echo "error: directory not found: $IMG_DIR" >&2
  exit 1
fi

count=0
shopt -s nullglob
for src in "$IMG_DIR"/*.png "$IMG_DIR"/*.jpg "$IMG_DIR"/*.jpeg; do
  out="${src%.*}.webp"
  if command -v cwebp >/dev/null 2>&1; then
    cwebp -quiet -q "$QUALITY" "$src" -o "$out"
  else
    python3 - "$src" "$out" "$QUALITY" <<'PY'
import sys
from PIL import Image
src, out, q = sys.argv[1], sys.argv[2], int(sys.argv[3])
Image.open(src).save(out, "WEBP", quality=q, method=6)
PY
  fi
  echo "optimized: $src -> $out"
  count=$((count + 1))
done

echo "done: converted $count image(s) in $IMG_DIR"
